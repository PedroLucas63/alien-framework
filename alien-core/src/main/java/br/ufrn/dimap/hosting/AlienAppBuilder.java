package br.ufrn.dimap.hosting;

import br.ufrn.dimap.annotations.dependency_injection.Lifecycle;
import br.ufrn.dimap.configuration.ConfigurationManager;
import br.ufrn.dimap.configuration.IConfiguration;
import br.ufrn.dimap.configuration.IConfigurationSource;
import br.ufrn.dimap.configuration.sources.InternalConfigurationSource;
import br.ufrn.dimap.configuration.sources.JsonConfigurationSource;
import br.ufrn.dimap.discovery.AssemblyDiscovery;
import br.ufrn.dimap.dependency_injection.IInversionOfControl;
import br.ufrn.dimap.dependency_injection.IServiceScopeFactory;
import br.ufrn.dimap.factories.HttpRequestFactory;
import br.ufrn.dimap.factories.HttpResponseFactory;
import br.ufrn.dimap.invocation.*;
import br.ufrn.dimap.options.HttpMessageOptions;
import br.ufrn.dimap.pipeline.IAfterInterceptor;
import br.ufrn.dimap.pipeline.IBeforeInterceptor;
import br.ufrn.dimap.pipeline.IExceptionHandler;
import br.ufrn.dimap.pipeline.IInvoker;
import br.ufrn.dimap.pipeline.IMiddleware;
import br.ufrn.dimap.pipeline.IParameterBinder;
import br.ufrn.dimap.pipeline.InterceptorPipeline;
import br.ufrn.dimap.pipeline.MiddlewarePipeline;
import br.ufrn.dimap.pipeline.OvniInvoker;
import br.ufrn.dimap.pipeline.RequestDispatcher;
import br.ufrn.dimap.pipeline.UniversalTranslator;
import br.ufrn.dimap.pipeline.binders.FileBodyBinder;
import br.ufrn.dimap.pipeline.binders.HeaderBinder;
import br.ufrn.dimap.pipeline.binders.HttpContextBinder;
import br.ufrn.dimap.pipeline.binders.JsonBodyBinder;
import br.ufrn.dimap.pipeline.binders.ParamBinder;
import br.ufrn.dimap.pipeline.binders.ProcessContextBinder;
import br.ufrn.dimap.pipeline.binders.QueryBinder;
import br.ufrn.dimap.pipeline.binders.SpawningPoolBinder;
import br.ufrn.dimap.pipeline.interceptors.AddSessionIdHeaderInterceptor;
import br.ufrn.dimap.pipeline.interceptors.ExceptionInterceptor;
import br.ufrn.dimap.pipeline.interceptors.ProcessFinishInterceptor;
import br.ufrn.dimap.pipeline.middlewares.RoutingMiddleware;
import br.ufrn.dimap.pipeline.middlewares.ScopeMiddleware;
import br.ufrn.dimap.routing.IRouteMatcher;
import br.ufrn.dimap.routing.IRouteRegistry;
import br.ufrn.dimap.routing.types.EndpointDescriptor;
import br.ufrn.dimap.serializers.ByteArrayBodySerializer;
import br.ufrn.dimap.serializers.FileBodySerializer;
import br.ufrn.dimap.serializers.FormUrlEncodedBodySerializer;
import br.ufrn.dimap.serializers.IHttpBodySerializer;
import br.ufrn.dimap.serializers.JsonBodySerializer;
import br.ufrn.dimap.serializers.TextBodySerializer;
import br.ufrn.dimap.serializers.XmlBodySerializer;
import br.ufrn.dimap.spawning_pool.SpawningPoolManager;
import br.ufrn.dimap.star_map.StarMapManager;
import br.ufrn.dimap.transport.HttpBeamProtocol;
import br.ufrn.dimap.transport.IBeamDispatcher;
import br.ufrn.dimap.transport.IBeamProtocol;
import br.ufrn.dimap.transport.IBeamProtocolFactory;
import br.ufrn.dimap.types.HttpVersion;

import java.lang.annotation.Annotation;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * Builder for configuring and assembling an {@link AlienApp} instance.
 */
public class AlienAppBuilder implements IAlienAppBuilder {

    private static final int DEFAULT_PORT = 8080;

    private final SpawningPoolManager spawningPoolManager;
    private final ConfigurationManager configurationManager;
    private final StarMapManager starMapManager;

    private final List<IMiddleware> middlewares = new ArrayList<>();
    private final List<IBeforeInterceptor> beforeInterceptors = new ArrayList<>();
    private final List<IAfterInterceptor> afterInterceptors = new ArrayList<>();
    private IExceptionHandler exceptionHandler;
    private final List<IParameterBinder> parameterBinders = new ArrayList<>();
    private IBeamProtocol protocol;
    private IBeamProtocolFactory protocolFactory;
    private final List<Class<? extends IHostedService>> hostedServicesTypes = new ArrayList<>();
    private final List<IHttpBodySerializer> bodySerializers = new ArrayList<>();

    public AlienAppBuilder(Class<?> clazz) {
        Objects.requireNonNull(clazz, "Anchor class must not be null");

        this.spawningPoolManager = new SpawningPoolManager();
        this.configurationManager = new ConfigurationManager(spawningPoolManager);
        this.starMapManager = new StarMapManager();

        spawningPoolManager.registerEternal(IInversionOfControl.class, spawningPoolManager);
        spawningPoolManager.registerEternal(IServiceScopeFactory.class, spawningPoolManager);
        spawningPoolManager.registerEternal(IConfiguration.class, configurationManager);
        spawningPoolManager.registerEternal(IRouteRegistry.class, starMapManager);
        spawningPoolManager.registerEternal(IRouteMatcher.class, starMapManager);
        spawningPoolManager.registerEternal(IPollObjectManager.class, PollObjectManager.class);
        spawningPoolManager.registerEternal(IResultCallbackHandler.class, ResultCallbackHandler.class);

        addHostedServices(PassivateHosted.class);
        addHostedServices(RemovePollObjectsHosted.class);

        starMapManager.registerController(PollObjectController.class);

        configurationManager.addSource(new InternalConfigurationSource());
        loadDefaultJsonConfiguration();
        AssemblyDiscovery.registerPackage(clazz);
    }

    private void loadDefaultJsonConfiguration() {
        try {
            configurationManager.addSource(new JsonConfigurationSource("appsettings.json"));
        } catch (IllegalArgumentException ignored) {
            // appsettings.json is optional; ignore if absent on disk and in classpath resources.
        }
    }

    @Override
    public IInversionOfControl getServices() {
        return spawningPoolManager;
    }

    @Override
    public IConfiguration getConfiguration() {
        return configurationManager;
    }

    @Override
    public IRouteRegistry getRoutes() {
        return starMapManager;
    }

    @Override
    public IAlienAppBuilder addConfigurationSource(IConfigurationSource source) {
        configurationManager.addSource(source);
        return this;
    }

    @Override
    public IAlienAppBuilder addModule(IAlienModule module) {
        module.configure(this);
        return this;
    }

    @Override
    public <TModule extends IAlienModule> IAlienAppBuilder addModules(Class<TModule> type) {
        try {
            TModule module = type.getDeclaredConstructor().newInstance();
            module.configure(this);
            return this;
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Failed to instantiate module: " + type.getName(), e);
        }
    }

    @Override
    public IAlienAppBuilder useMiddleware(IMiddleware middleware) {
        middlewares.add(middleware);
        return this;
    }

    @Override
    public IAlienAppBuilder addBeforeInterceptor(IBeforeInterceptor beforeInterceptor) {
        beforeInterceptors.add(beforeInterceptor);
        return this;
    }

    @Override
    public IAlienAppBuilder addAfterInterceptor(IAfterInterceptor afterInterceptor) {
        afterInterceptors.add(afterInterceptor);
        return this;
    }

    @Override
    public IAlienAppBuilder addExceptionHandler(IExceptionHandler exceptionHandler) {
        this.exceptionHandler = exceptionHandler;
        return this;
    }

    @Override
    public IAlienAppBuilder addParameterBinder(IParameterBinder parameterBinder) {
        parameterBinders.add(parameterBinder);
        return this;
    }

    @Override
    public IAlienAppBuilder useProtocol(IBeamProtocol protocol) {
        this.protocol = protocol;
        this.protocolFactory = null;
        return this;
    }

    @Override
    public IAlienAppBuilder useProtocol(IBeamProtocolFactory protocol) {
        this.protocolFactory = protocol;
        this.protocol = null;
        return this;
    }

    @Override
    public <THostedService extends IHostedService> IAlienAppBuilder addHostedServices(Class<THostedService> type) {
        spawningPoolManager.registerEternal(type);
        hostedServicesTypes.add(type);
        return this;
    }

    @Override
    public <THostedService extends IHostedService> IAlienAppBuilder addHostedServices(THostedService service) {
        spawningPoolManager.registerEternal(service);
        hostedServicesTypes.add((Class<? extends IHostedService>) service.getClass());
        return this;
    }

    public IAlienAppBuilder addDefaultParameterBinders() {
        parameterBinders.addAll(List.of(
                new HttpContextBinder(),
                new ProcessContextBinder(),
                new SpawningPoolBinder(),
                new HeaderBinder(),
                new ParamBinder(),
                new QueryBinder(),
                new FileBodyBinder(),
                new JsonBodyBinder()
        ));
        return this;
    }

    public IAlienAppBuilder addDefaultBodySerializers() {
        bodySerializers.addAll(List.of(
                new TextBodySerializer(),
                new ByteArrayBodySerializer(),
                new FileBodySerializer(),
                new FormUrlEncodedBodySerializer(),
                new XmlBodySerializer(),
                new JsonBodySerializer()
        ));
        return this;
    }

    @Override
    public IAlienApp build() {
        ensureHttpMessageOptions();
        ensureHttpResponseFactory();
        ensureHttpRequestFactory();
        ensureControllersRegistered();
        ensureDispatcher();
        ensureProtocol();
        ensureAlienApp();

        return spawningPoolManager.spawn(IAlienApp.class);
    }

    private void ensureHttpMessageOptions() {
        if (spawningPoolManager.contains(HttpMessageOptions.class)) {
            return;
        }
        if (bodySerializers.isEmpty()) {
            addDefaultBodySerializers();
        }

        HttpMessageOptions messageOptions = HttpMessageOptions.builder()
                .withVersion(HttpVersion.Http1_1)
                .withBodySerializers(bodySerializers)
                .build();

        spawningPoolManager.registerEternal(messageOptions);
    }

    private void ensureHttpResponseFactory() {
        if (spawningPoolManager.contains(HttpResponseFactory.class)) {
            return;
        }

        spawningPoolManager.registerEternal(HttpResponseFactory.class);
    }

    private void ensureHttpRequestFactory() {
        if (spawningPoolManager.contains(HttpRequestFactory.class)) {
            return;
        }

        spawningPoolManager.registerEternal(HttpRequestFactory.class);
    }

    private void ensureControllersRegistered() {
        for (EndpointDescriptor endpoint : starMapManager.getEndpoints()) {
            Class<?> controllerType = endpoint.controllerType();
            if (Modifier.isAbstract(controllerType.getModifiers())
                    || controllerType.isInterface()
                    || spawningPoolManager.contains(controllerType)) {
                continue;
            }

            if (hasLifecycleAnnotation(controllerType)) {
                spawningPoolManager.register(controllerType);
            } else {
                spawningPoolManager.registerPerRequest(controllerType);
            }
        }
    }

    private static boolean hasLifecycleAnnotation(Class<?> type) {
        if (type.isAnnotationPresent(Lifecycle.class)) {
            return true;
        }
        for (Annotation annotation : type.getAnnotations()) {
            if (annotation.annotationType().isAnnotationPresent(Lifecycle.class)) {
                return true;
            }
        }
        return false;
    }

    private void ensureProtocol() {
        if (spawningPoolManager.contains(IBeamProtocol.class)) {
            return;
        }

        IBeamDispatcher beamDispatcher = spawningPoolManager.spawn(IBeamDispatcher.class);
        IBeamProtocol resolvedProtocol;

        if (protocol != null) {
            resolvedProtocol = protocol;
        } else {
            int port = configurationManager.tryGet("PORT")
                    .map(value -> Integer.parseInt(value.trim()))
                    .orElse(DEFAULT_PORT);

            resolvedProtocol = protocolFactory != null
                    ? protocolFactory.create(beamDispatcher, port)
                    : new HttpBeamProtocol(beamDispatcher, port);
        }

        spawningPoolManager.registerEternal(IBeamProtocol.class, resolvedProtocol);
    }

    private void ensureDispatcher() {
        if (spawningPoolManager.contains(IBeamDispatcher.class)) {
            return;
        }

        ensurePipelineComponents();
        spawningPoolManager.registerEternal(IBeamDispatcher.class, RequestDispatcher.class);
    }

    private void ensurePipelineComponents() {
        if (!spawningPoolManager.contains(IExceptionHandler.class)) {
            if (exceptionHandler != null) {
                spawningPoolManager.registerEternal(IExceptionHandler.class, exceptionHandler);
            } else {
                spawningPoolManager.registerEternal(IExceptionHandler.class, ExceptionInterceptor.class);
            }
        }

        registerEternalIfAbsent(ScopeMiddleware.class);
        registerEternalIfAbsent(RoutingMiddleware.class);
        registerEternalIfAbsent(AddSessionIdHeaderInterceptor.class);
        registerEternalIfAbsent(ProcessFinishInterceptor.class);

        if (!spawningPoolManager.contains(IInvoker.class)) {
            spawningPoolManager.registerEternal(IInvoker.class, OvniInvoker.class);
        }

        if (!spawningPoolManager.contains(MiddlewarePipeline.class)) {
            List<IMiddleware> pipeline = new ArrayList<>();
            pipeline.add(spawningPoolManager.spawn(ScopeMiddleware.class));
            pipeline.addAll(middlewares);
            pipeline.add(spawningPoolManager.spawn(RoutingMiddleware.class));
            spawningPoolManager.registerEternal(new MiddlewarePipeline(pipeline));
        }

        if (!spawningPoolManager.contains(UniversalTranslator.class)) {
            if (parameterBinders.isEmpty()) {
                addDefaultParameterBinders();
            }
            spawningPoolManager.registerEternal(new UniversalTranslator(parameterBinders));
        }

        if (!spawningPoolManager.contains(InterceptorPipeline.class)) {
            List<IAfterInterceptor> allAfterInterceptors = new ArrayList<>(afterInterceptors);
            allAfterInterceptors.add(spawningPoolManager.spawn(IExceptionHandler.class));
            allAfterInterceptors.add(spawningPoolManager.spawn(AddSessionIdHeaderInterceptor.class));
            allAfterInterceptors.add(spawningPoolManager.spawn(ProcessFinishInterceptor.class));

            spawningPoolManager.registerEternal(new InterceptorPipeline(
                    spawningPoolManager.spawn(UniversalTranslator.class),
                    beforeInterceptors,
                    allAfterInterceptors,
                    spawningPoolManager.spawn(IInvoker.class)
            ));
        }
    }

    private void ensureAlienApp() {
        if (spawningPoolManager.contains(IAlienApp.class)) {
            return;
        }

        spawningPoolManager.registerEternal(
                IAlienApp.class,
                new AlienApp(
                        spawningPoolManager,
                        configurationManager,
                        starMapManager,
                        spawningPoolManager.spawn(IBeamProtocol.class),
                        hostedServicesTypes
                )
        );
    }

    private void registerEternalIfAbsent(Class<?> type) {
        if (!spawningPoolManager.contains(type)) {
            spawningPoolManager.registerEternal(type);
        }
    }
}
