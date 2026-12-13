package com.recursion.context;

import com.recursion.annotation.*;
import com.recursion.exception.BeanCreationException;
import com.recursion.exception.BeanDefinitionException;
import com.recursion.exception.BeanNotOfRequiredTypeException;
import com.recursion.exception.NoSuchBeanDefinitionException; // 【新增】
import com.recursion.exception.NoUniqueBeanDefinitionException;
import com.recursion.exception.UnsatisfiedDependencyException;
import com.recursion.io.PropertyResolver;
import com.recursion.io.ResourceResolver;
import com.recursion.utils.ClassUtils;
import jakarta.annotation.Nullable;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.annotation.Annotation;
import java.lang.reflect.*;
import java.util.*;
import java.util.stream.Collectors;

public class AnnotationConfigApplicationContext implements ConfigurableApplicationContext {
    protected final Logger logger = LoggerFactory.getLogger(getClass());
    protected final PropertyResolver propertyResolver;
    protected final Map<String, BeanDefinition> beans;
    private List<BeanPostProcessor> beanPostProcessors = new ArrayList<>();
    // 追踪当前正在创建的 Bean 名称，用于检测强依赖循环依赖
    private Set<String> creatingBeanNames;

    public AnnotationConfigApplicationContext(PropertyResolver propertyResolver, Class<?> configClass) {
        this.propertyResolver = propertyResolver;

        Set<String> beanClassNames = scanForClassNames(configClass);

        this.beans = createBeanDefinitions(beanClassNames);
        this.creatingBeanNames = new HashSet<>();

        // 在创建 Bean 之前注册当前容器，确保 BeanPostProcessor 等组件在创建阶段可通过 ApplicationContextUtils 获取容器:
        ApplicationContextUtils.setApplicationContext(this);

        // 1. 先创建 @Configuration 类型的工厂 Bean:
        this.beans.values().stream()
                .filter(this::isConfigurationDefinition)
                .sorted()
                .forEach(this::createBeanAsEarlySingleton);

        // 2. 再创建 BeanPostProcessor 类型的 Bean，收集完后统一加入列表:
        List<BeanPostProcessor> processors = this.beans.values().stream()
                .filter(this::isBeanPostProcessorDefinition)
                .sorted()
                .map(def -> (BeanPostProcessor) createBeanAsEarlySingleton(def))
                .collect(Collectors.toList());
        this.beanPostProcessors.addAll(processors);

        // 3. 处理器全部就绪后，再创建其余强依赖 Bean 和普通 Bean:
        createStrongDependencyBeans();
        createNormalBeans();

        // 4. 注入依赖 & 初始化:
        this.beans.values().forEach(this::injectBean);
        this.beans.values().forEach(this::initBean);
    }

    private boolean isConfigurationDefinition(BeanDefinition def) {
        return ClassUtils.findAnnotation(def.getBeanClass(), Configuration.class) != null;
    }

    /**
     * 判断 bean 是否是 BeanPostProcessor
     */
    private boolean isBeanPostProcessorDefinition(BeanDefinition def) {
        return BeanPostProcessor.class.isAssignableFrom(def.getBeanClass());
    }

    private void initBean(BeanDefinition def) {
        Object proxiedInstance = getProxiedInstance(def);
        callMethod(proxiedInstance, def.getInitMethod(), def.getInitMethodName());
        for (BeanPostProcessor processor : beanPostProcessors) {
            Object processed = processor.postProcessAfterInitialization(def.getInstance(), def.getName());
            if (processed == null) {
                throw new BeanCreationException(String.format(
                        "PostBeanProcessor returns null when process bean '%s' by %s", def.getName(), processor));
            }
            if (def.getInstance() != processed) {
                def.setInstance(processed);
            }
        }
    }

    private void callMethod(Object beanInstance, Method method, String namedMethod) {
        // 1. 优先调用 @PostConstruct / @PreDestroy 扫描到的 Method 对象:
        if (method != null) {
            method.setAccessible(true);
            try {
                method.invoke(beanInstance);
            } catch (ReflectiveOperationException e) {
                throw new BeanCreationException(e);
            }
        }
        // 2. 否则按 @Bean(initMethod="xxx" / destroyMethod="xxx") 指定的字符串方法名查找并调用:
        else if (namedMethod != null) {
            Method named = ClassUtils.getNamedMethod(beanInstance.getClass(), namedMethod);
            named.setAccessible(true);
            try {
                named.invoke(beanInstance);
            } catch (ReflectiveOperationException e) {
                throw new BeanCreationException(e);
            }
        }
    }

    private void injectBean(BeanDefinition def) {
        Object beanInstance = getProxiedInstance(def);
        try {
            injectProperties(def, def.getBeanClass(), beanInstance);
        } catch (ReflectiveOperationException e) {
            throw new BeanCreationException(e);
        }
    }

    private Object getProxiedInstance(BeanDefinition def) {
        Object beanInstance = def.getInstance();
        // 拷贝一份再倒序，剥离多层代理，找回最底层的原始 Bean:
        List<BeanPostProcessor> reversedBeanPostProcessors = new ArrayList<>(this.beanPostProcessors);
        Collections.reverse(reversedBeanPostProcessors);
        for (BeanPostProcessor beanPostProcessor : reversedBeanPostProcessors) {
            Object restoredInstance = beanPostProcessor.postProcessOnSetProperty(beanInstance, def.getName());
            if (restoredInstance != beanInstance) {
                beanInstance = restoredInstance;
            }
        }
        return beanInstance;
    }

    private void injectProperties(BeanDefinition def, Class<?> clazz, Object bean) throws ReflectiveOperationException {
        // 1. 在当前类查找 Field 和 Method 并尝试注入:
        for (Field f : clazz.getDeclaredFields()) {
            tryInjectProperties(def, clazz, bean, f);
        }
        for (Method m : clazz.getDeclaredMethods()) {
            tryInjectProperties(def, clazz, bean, m);
        }
        // 2. 递归向父类查找 Field 和 Method 并注入:
        Class<?> superClazz = clazz.getSuperclass();
        if (superClazz != null && superClazz != Object.class) {
            injectProperties(def, superClazz, bean);
        }
    }

    private void tryInjectProperties(BeanDefinition def, Class<?> clazz, Object bean, AccessibleObject acc)
            throws IllegalAccessException, InvocationTargetException {
        Value value = acc.getAnnotation(Value.class);
        Autowired autowired = acc.getAnnotation(Autowired.class);
        if (value == null && autowired == null) {
            return;
        }

        Field field = null;
        Method method = null;
        if (acc instanceof Field f) {
            checkFieldOrMethod(f);
            f.setAccessible(true);
            field = f;
        }
        if (acc instanceof Method m) {
            checkFieldOrMethod(m);
            if (m.getParameterCount() != 1) {
                throw new BeanDefinitionException(
                        String.format("Cannot inject a non-setter method %s for bean '%s': %s",
                                m.getName(), def.getName(), def.getBeanClass().getName()));
            }
            m.setAccessible(true);
            method = m;
        }

        String accessibleName = field != null ? field.getName() : method.getName();
        Class<?> accessibleType = field != null ? field.getType() : method.getParameterTypes()[0];

        if (value != null && autowired != null) {
            throw new BeanCreationException(
                    String.format("Cannot specify both @Autowired and @Value when inject %s.%s for bean '%s': %s",
                            clazz.getSimpleName(), accessibleName, def.getName(), def.getBeanClass().getName()));
        }

        // @Value 注入:
        if (value != null) {
            Object propValue = this.propertyResolver.getRequiredProperty(value.value(), accessibleType);
            if (field != null) {
                logger.atDebug().log("Field injection: {}.{} = {}", def.getBeanClass().getName(), accessibleName, propValue);
                field.set(bean, propValue);
            }
            if (method != null) {
                logger.atDebug().log("Method injection: {}.{} ({})", def.getBeanClass().getName(), accessibleName, propValue);
                method.invoke(bean, propValue);
            }
        }

        // @Autowired 注入:
        if (autowired != null) {
            String name = autowired.name();
            boolean required = autowired.value();
            Object depends = name.isEmpty() ? findBean(accessibleType) : findBean(name, accessibleType);
            if (required && depends == null) {
                throw new UnsatisfiedDependencyException(
                        String.format("Dependency bean not found when inject %s.%s for bean '%s': %s",
                                clazz.getSimpleName(), accessibleName, def.getName(), def.getBeanClass().getName()));
            }
            if (depends != null) {
                if (field != null) {
                    logger.atDebug().log("Field injection: {}.{} = {}", def.getBeanClass().getName(), accessibleName, depends);
                    field.set(bean, depends);
                }
                if (method != null) {
                    logger.atDebug().log("Method injection: {}.{} ({})", def.getBeanClass().getName(), accessibleName, depends);
                    method.invoke(bean, depends);
                }
            }
        }
    }

    @SuppressWarnings("unchecked")
    protected <T> T findBean(Class<T> requiredType) {
        BeanDefinition def = findBeanDefinition(requiredType);
        if (def == null) {
            return null;
        }
        return (T) def.getRequiredInstance();
    }

    @SuppressWarnings("unchecked")
    protected <T> T findBean(String name, Class<T> requiredType) {
        BeanDefinition def = findBeanDefinition(name, requiredType);
        if (def == null) {
            return null;
        }
        return (T) def.getRequiredInstance();
    }

    void checkFieldOrMethod(Member m) {
        int mod = m.getModifiers();
        if (Modifier.isStatic(mod)) {
            throw new BeanDefinitionException("Cannot inject static field or method: " + m);
        }
        if (Modifier.isFinal(mod)) {
            if (m instanceof Field field) {
                throw new BeanDefinitionException("Cannot inject final field: " + field);
            }
            if (m instanceof Method method) {
                logger.warn("Inject final method should be careful because it is not called on target bean when bean is proxied and may cause NullPointerException.");
            }
        }
    }

    /**
     * 创建强依赖注入的Bean，即通过构造器参数或@Bean工厂方法参数注入依赖的Bean，依赖的Bean按需创建。
     */
    void createStrongDependencyBeans() {
        for (BeanDefinition def : sortedBeanDefinitions()) {
            if (isStrongDependencyBean(def)) {
                createBeanIfNecessary(def);
            }
        }
    }

    /**
     * 创建普通Bean，即可以直接通过无参构造器创建的Bean。
     */
    void createNormalBeans() {
        for (BeanDefinition def : sortedBeanDefinitions()) {
            if (!isStrongDependencyBean(def)) {
                createBeanIfNecessary(def);
            }
        }
    }

    private List<BeanDefinition> sortedBeanDefinitions() {
        List<BeanDefinition> defs = new ArrayList<>(this.beans.values());
        defs.sort(BeanDefinition::compareTo);
        return defs;
    }

    /**
     * 强依赖Bean：由@Bean工厂方法创建，或构造器带有参数。
     */
    boolean isStrongDependencyBean(BeanDefinition def) {
        if (def.getFactoryMethod() != null) {
            return true;
        }
        Constructor<?> constructor = def.getConstructor();
        return constructor != null && constructor.getParameterCount() > 0;
    }

    void createBeanIfNecessary(BeanDefinition def) {
        if (def.getInstance() == null) {
            createBeanAsEarlySingleton(def);
        }
    }

    /**
     * 【新增接口实现】实现 ConfigurableApplicationContext.createBeanAsEarlySingleton
     * 直接复用你原来的 getBeanInstance 逻辑：未创建则立即创建，若正在创建中则抛循环依赖异常。
     */
    @Override
    public Object createBeanAsEarlySingleton(BeanDefinition def) {
        return getBeanInstance(def);
    }

    /**
     * 获取Bean实例，未创建则立即创建；若该Bean正处于创建过程中，说明存在强依赖循环依赖。
     */
    Object getBeanInstance(BeanDefinition def) {
        // 命中单例缓存
        if (def.getInstance() != null) {
            return def.getInstance();
        }
        // 强依赖循环依赖熔断
        if (creatingBeanNames.contains(def.getName())) {
            throw new BeanCreationException(String.format("Circular dependency detected when create bean '%s'.", def.getName()));
        }
        // 没创建就去递归创建
        createBean(def);
        return def.getRequiredInstance();
    }

    void createBean(BeanDefinition def) {
        logger.atDebug().log("create bean: {}", def.getName());
        // 标记当前正在创建的Bean，用于检测强依赖循环依赖
        creatingBeanNames.add(def.getName());
        try {
            Object instance = def.getFactoryMethod() == null
                    ? createInstanceByConstructor(def)
                    : createInstanceByFactoryMethod(def);
            def.setInstance(instance);
            for (BeanPostProcessor processor : this.beanPostProcessors) {
                Object processed = processor.postProcessBeforeInitialization(def.getInstance(), def.getName());
                if (processed == null) {
                    throw new BeanCreationException(String.format(
                            "PostBeanProcessor returns null when process bean '%s' by %s", def.getName(), processor));
                }
                if (def.getInstance() != processed) {
                    logger.atDebug().log("Bean '{}' was replaced by post processor {}.", def.getName(), processor.getClass().getName());
                    def.setInstance(processed);
                }
            }
        } finally {
            // 避免菱形依赖
            this.creatingBeanNames.remove(def.getName());
        }
    }

    Object createInstanceByConstructor(BeanDefinition def) {
        Constructor<?> constructor = def.getConstructor();
        Object[] args = getDependencies(def, constructor.getParameterTypes(), constructor.getParameterAnnotations());
        try {
            return constructor.newInstance(args);
        } catch (InvocationTargetException e) {
            throw new BeanCreationException(String.format("Exception when create bean '%s'.", def.getName()), e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new BeanCreationException(String.format("Exception when create bean '%s'.", def.getName()), e);
        }
    }

    Object createInstanceByFactoryMethod(BeanDefinition def) {
        Method factoryMethod = def.getFactoryMethod();
        BeanDefinition factoryDef = findBeanDefinition(def.getFactoryName());
        if (factoryDef == null) {
            throw new UnsatisfiedDependencyException(
                    String.format("Factory bean '%s' not found when create bean '%s'.", def.getFactoryName(), def.getName()));
        }
        Object factoryInstance = getBeanInstance(factoryDef);
        Object[] args = getDependencies(def, factoryMethod.getParameterTypes(), factoryMethod.getParameterAnnotations());
        try {
            return factoryMethod.invoke(factoryInstance, args);
        } catch (InvocationTargetException e) {
            throw new BeanCreationException(String.format("Exception when create bean '%s'.", def.getName()), e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new BeanCreationException(String.format("Exception when create bean '%s'.", def.getName()), e);
        }
    }

    Object[] getDependencies(BeanDefinition def, Class<?>[] paramTypes, Annotation[][] paramAnnos) {
        Object[] args = new Object[paramTypes.length];
        for (int i = 0; i < paramTypes.length; i++) {
            args[i] = getDependency(def, paramTypes[i], paramAnnos[i]);
        }
        return args;
    }

    /**
     * 解析一个注入参数：@Value注入配置值；@Autowired可按name注入；否则按类型查找。找不到时，非必需注入返回null，否则抛出异常。
     */
    @Nullable
    Object getDependency(BeanDefinition def, Class<?> paramType, Annotation[] annos) {
        Value value = ClassUtils.getAnnotation(annos, Value.class);
        Autowired autowired = ClassUtils.getAnnotation(annos, Autowired.class);
        if (value != null && autowired != null) {
            throw new BeanCreationException(
                    String.format("Bean '%s' has both @Value and @Autowired annotation.", def.getName()));
        }
        if (value == null && autowired == null) {
            throw new BeanCreationException(
                    String.format("Must specify @Autowired or @Value when create bean '%s': %s.",
                            def.getName(), def.getBeanClass().getName()));
        }
        if (value != null) {
            return this.propertyResolver.getRequiredProperty(value.value(), paramType);
        }
        boolean required = autowired.value();
        BeanDefinition definition = autowired.name().isEmpty()
                ? findBeanDefinition(paramType)
                : findBeanDefinition(autowired.name(), paramType);
        if (definition == null) {
            if (required || paramType.isPrimitive()) {
                throw new UnsatisfiedDependencyException(String.format("Required dependency '%s' not found when create bean '%s'.",
                        paramType.getName(), def.getName()));
            }
            return null;
        }
        return getBeanInstance(definition);
    }

    protected Set<String> scanForClassNames(Class<?> configClass) {
        ComponentScan scan = ClassUtils.findAnnotation(configClass, ComponentScan.class);
        final String[] scanPackages = scan == null || scan.value().length == 0
                ? new String[] { configClass.getPackage().getName() }
                : scan.value();
        logger.atInfo().log("component scan in packages: {}", Arrays.toString(scanPackages));
        Set<String> classNameSet = new HashSet<>();
        for (String pkg : scanPackages) {
            logger.atDebug().log("scan package: {}", pkg);
            var rr = new ResourceResolver(pkg);
            var classList = rr.scan(res -> {
                String name = res.name();
                if (name.endsWith(".class")) {
                    return name.substring(0, name.length() - 6).replace("/", ".").replace("\\", ".");
                }
                return null;
            });
            if (logger.isDebugEnabled()) {
                classList.forEach(className -> logger.debug("class found by component scan: {}", className));
            }
            classNameSet.addAll(classList);
        }
        Import importConfig = configClass.getAnnotation(Import.class);
        if (importConfig != null) {
            for (Class<?> importConfigClass : importConfig.value()) {
                String importClassName = importConfigClass.getName();
                if (classNameSet.contains(importClassName)) {
                    logger.warn("ignore import: {} for it is already been scanned.", importClassName);
                } else {
                    logger.debug("class found by import: {}", importClassName);
                    classNameSet.add(importClassName);
                }
            }
        }
        return classNameSet;
    }

    private Map<String, BeanDefinition> createBeanDefinitions(Set<String> classNameSet) {
        Map<String, BeanDefinition> defs = new HashMap<>();
        for (String className : classNameSet) {
            Class<?> clazz;
            try {
                clazz = Class.forName(className);
            } catch (ClassNotFoundException e) {
                throw new BeanCreationException(e);
            }
            if (clazz.isAnnotation() || clazz.isEnum() || clazz.isInterface() || clazz.isRecord()) {
                continue;
            }
            Component component = ClassUtils.findAnnotation(clazz, Component.class);
            if (component != null) {
                logger.atDebug().log("found component: {}", clazz.getName());
                int mod = clazz.getModifiers();
                if (Modifier.isAbstract(mod)) {
                    throw new BeanDefinitionException("@Component class " + clazz.getName() + " must not be abstract.");
                }
                if (Modifier.isPrivate(mod)) {
                    throw new BeanDefinitionException("@Component class " + clazz.getName() + " must not be private.");
                }

                String beanName = ClassUtils.getBeanName(clazz);
                var def = new BeanDefinition(beanName, clazz, getSuitableConstructor(clazz), getOrder(clazz), clazz.isAnnotationPresent(Primary.class),
                        null, null,
                        ClassUtils.findAnnotationMethod(clazz, PostConstruct.class),
                        ClassUtils.findAnnotationMethod(clazz, PreDestroy.class));
                addBeanDefinitions(defs, def);
                logger.atDebug().log("define bean: {}", def);

                Configuration configuration = ClassUtils.findAnnotation(clazz, Configuration.class);
                if (configuration != null) {
                    scanFactoryMethods(beanName, clazz, defs);
                }
            }
        }
        return defs;
    }

    private void scanFactoryMethods(String factoryBeanName, Class<?> clazz, Map<String, BeanDefinition> defs) {
        for (Method method : clazz.getDeclaredMethods()) {
            Bean bean = method.getAnnotation(Bean.class);
            if (bean != null) {
                int mod = method.getModifiers();
                if (Modifier.isAbstract(mod)) {
                    throw new BeanDefinitionException("@Bean method " + clazz.getName() + "." + method.getName() + " must not be abstract.");
                }
                if (Modifier.isFinal(mod)) {
                    throw new BeanDefinitionException("@Bean method " + clazz.getName() + "." + method.getName() + " must not be final.");
                }
                if (Modifier.isPrivate(mod)) {
                    throw new BeanDefinitionException("@Bean method " + clazz.getName() + "." + method.getName() + " must not be private.");
                }
                Class<?> beanClass = method.getReturnType();
                if (beanClass.isPrimitive()) {
                    throw new BeanDefinitionException("@Bean method " + clazz.getName() + "." + method.getName() + " must not return primitive type.");
                }
                if (beanClass == void.class || beanClass == Void.class) {
                    throw new BeanDefinitionException("@Bean method " + clazz.getName() + "." + method.getName() + " must not return void.");
                }
                var def = new BeanDefinition(ClassUtils.getBeanName(method), beanClass, factoryBeanName, method, getOrder(method),
                        method.isAnnotationPresent(Primary.class),
                        bean.initMethod().isEmpty() ? null : bean.initMethod(),
                        bean.destroyMethod().isEmpty() ? null : bean.destroyMethod(),
                        null, null);
                addBeanDefinitions(defs, def);
                logger.atDebug().log("define bean: {}", def);
            }
        }
    }

    void addBeanDefinitions(Map<String, BeanDefinition> defs, BeanDefinition def) {
        if (defs.containsKey(def.getName())) {
            throw new BeanDefinitionException("Duplicate bean definition found: " + def.getName());
        }
        defs.put(def.getName(), def);
    }

    int getOrder(Method method) {
        Order order = method.getAnnotation(Order.class);
        return order == null ? Integer.MAX_VALUE : order.value();
    }

    int getOrder(Class<?> clazz) {
        Order order = clazz.getAnnotation(Order.class);
        return order == null ? Integer.MAX_VALUE : order.value();
    }

    Constructor<?> getSuitableConstructor(Class<?> clazz) {
        Constructor<?>[] constructors = clazz.getConstructors();
        if (constructors.length == 0) {
            constructors = clazz.getDeclaredConstructors();
            if (constructors.length != 1) {
                throw new BeanDefinitionException("More than one constructor found in class " + clazz.getName() + ".");
            }
        }
        if (constructors.length != 1) {
            throw new BeanDefinitionException("More than one constructor found in class " + clazz.getName() + ".");
        }
        return constructors[0];
    }

    @Override
    public boolean containsBean(String name) {
        return this.beans.containsKey(name);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T getBean(String name) {
        BeanDefinition def = findBeanDefinition(name);
        if (def == null) {
            throw new NoSuchBeanDefinitionException(String.format("No bean defined with name '%s'.", name));
        }
        return (T) def.getRequiredInstance();
    }

    @Override
    public <T> T getBean(String name, Class<T> requiredType) {
        T t = findBean(name, requiredType);
        if (t == null) {
            throw new NoSuchBeanDefinitionException(
                    String.format("No bean defined with name '%s' and type '%s'.", name, requiredType.getName()));
        }
        return t;
    }

    @Override
    public <T> T getBean(Class<T> requiredType) {
        T t = findBean(requiredType);
        if (t == null) {
            throw new NoSuchBeanDefinitionException(
                    String.format("No bean defined with type '%s'.", requiredType.getName()));
        }
        return t;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> List<T> getBeans(Class<T> requiredType) {
        List<BeanDefinition> defs = findBeanDefinitions(requiredType);
        if (defs.isEmpty()) {
            return List.of();
        }
        List<T> list = new ArrayList<>(defs.size());
        for (BeanDefinition def : defs) {
            list.add((T) def.getRequiredInstance());
        }
        return list;
    }

    @Override
    public void close() {
        logger.info("Closing {}...", this.getClass().getName());
        this.beans.values().forEach(def -> {
            Object beanInstance = getProxiedInstance(def);
            callMethod(beanInstance, def.getDestroyMethod(), def.getDestroyMethodName());
        });
        this.beans.clear();
        logger.info("{} closed.", this.getClass().getName());
        ApplicationContextUtils.setApplicationContext(null);
    }

    // ==================== 以下为 ConfigurableApplicationContext 接口实现 ====================

    /**
     * 根据Name查找BeanDefinition，如果Name不存在，返回null
     */
    @Nullable
    @Override
    public BeanDefinition findBeanDefinition(String name) {
        return this.beans.get(name);
    }

    /**
     * 根据Name和Type查找BeanDefinition，如果Name不存在，返回null，如果Name存在，但Type不匹配，抛出异常。
     */
    @Nullable
    @Override
    public BeanDefinition findBeanDefinition(String name, Class<?> requiredType) {
        BeanDefinition def = findBeanDefinition(name);
        if (def == null) {
            return null;
        }
        if (!requiredType.isAssignableFrom(def.getBeanClass())) {
            throw new BeanNotOfRequiredTypeException(String.format("Autowire required type '%s' but bean '%s' has actual type '%s'.",
                    requiredType.getName(), name, def.getBeanClass().getName()));
        }
        return def;
    }

    /**
     * 根据Type查找若干个BeanDefinition，返回0个或多个。
     */
    @Override
    public List<BeanDefinition> findBeanDefinitions(Class<?> type) {
        return this.beans.values().stream()
                .filter(def -> type.isAssignableFrom(def.getBeanClass()))
                .sorted()
                .collect(Collectors.toList());
    }

    /**
     * 根据Type查找某个BeanDefinition，如果不存在返回null，如果存在多个返回@Primary标注的一个，
     * 如果有多个@Primary标注，或没有@Primary标注但找到多个，均抛出NoUniqueBeanDefinitionException
     */
    @Nullable
    @Override
    public BeanDefinition findBeanDefinition(Class<?> type) {
        List<BeanDefinition> defs = findBeanDefinitions(type);
        if (defs.isEmpty()) {
            return null;
        }
        if (defs.size() == 1) {
            return defs.get(0);
        }
        List<BeanDefinition> primaryDefs = defs.stream().filter(BeanDefinition::isPrimary).collect(Collectors.toList());
        if (primaryDefs.size() == 1) {
            return primaryDefs.get(0);
        }
        if (primaryDefs.isEmpty()) {
            throw new NoUniqueBeanDefinitionException(String.format("Multiple bean with type '%s' found, but no @Primary specified.", type.getName()));
        } else {
            throw new NoUniqueBeanDefinitionException(String.format("Multiple bean with type '%s' found, and multiple @Primary specified.", type.getName()));
        }
    }
}