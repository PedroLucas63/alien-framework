package br.ufrn.dimap.pipeline;

import br.ufrn.dimap.annotations.invocation.FireAndForget;
import br.ufrn.dimap.annotations.invocation.PollObject;
import br.ufrn.dimap.annotations.invocation.ResultCallback;
import br.ufrn.dimap.annotations.invocation.SyncWithServer;
import br.ufrn.dimap.dependency_injection.IInversionOfControl;
import br.ufrn.dimap.dependency_injection.IServiceScope;
import br.ufrn.dimap.dependency_injection.IServiceScopeFactory;
import br.ufrn.dimap.dependency_injection.types.UserId;
import br.ufrn.dimap.factories.HttpResponseFactory;
import br.ufrn.dimap.invocation.IPollObjectManager;
import br.ufrn.dimap.invocation.IResultCallbackHandler;
import br.ufrn.dimap.pipeline.types.ProcessContext;
import br.ufrn.dimap.types.HttpResponse;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Default {@link IInvoker} implementation that instantiates controller classes via
 * {@link IInversionOfControl}, invokes the target endpoint method, and adapts its return
 * value into an {@link HttpResponse}.
 */
public class OvniInvoker implements IInvoker {
    private final IServiceScopeFactory serviceScopeFactory;
    private final IInversionOfControl inversionOfControl;
    private final HttpResponseFactory responseFactory;
    private final IPollObjectManager<?> pollObjectManager;
    private final IResultCallbackHandler resultCallbackHandler;

    public OvniInvoker(
            IServiceScopeFactory serviceScopeFactory,
            IPollObjectManager<?> pollObjectManager,
            IResultCallbackHandler resultCallbackHandler,
            IInversionOfControl inversionOfControl,
            HttpResponseFactory responseFactory
    ) {
        this.serviceScopeFactory = serviceScopeFactory;
        this.pollObjectManager = pollObjectManager;
        this.resultCallbackHandler = resultCallbackHandler;
        this.inversionOfControl = inversionOfControl;
        this.responseFactory = responseFactory;
    }

    @Override
    public void invoke(ProcessContext context) {
        var endpointDescriptor = Objects.requireNonNull(
                context.endpointDescriptor,
                "EndpointDescriptor must not be null"
        );

        switch (endpointDescriptor.invocationPattern()) {
            case FireAndForget fireAndForget -> {
                runAsync(context, null, null);
                context.httpContext.response = responseFactory.noContent();
            }
            case SyncWithServer syncWithServer -> {
                runAsync(context, null, null);
                context.httpContext.response = responseFactory.accepted();
            }
            case PollObject pollObject -> {
                handlePollObject(pollObjectManager, context);
            }
            case ResultCallback resultCallback -> {
                handleResultCallback(context);
            }
            case null -> {
                context.httpContext.response = adaptResponse(invokeMethod(context));
            }
            default -> {
                throw new IllegalStateException(
                        "Unsupported invocation pattern: " + endpointDescriptor.invocationPattern()
                );
            }
        }
    }

    private <TObjectId> void handlePollObject(IPollObjectManager<TObjectId> manager, ProcessContext context) {
        TObjectId id = manager.register();
        runAsync(
                context,
                object -> manager.registerObject(id, object),
                throwable -> {
                    manager.unregister(id);
                    throwable.printStackTrace(System.err);
                }
        );
        context.httpContext.response = responseFactory.accepted(id, "/__poll/" + id);
    }

    private void handleResultCallback(ProcessContext context) {
        runAsync(
                context,
                object -> resultCallbackHandler.handle(context, object),
                throwable -> resultCallbackHandler.handle(context, throwable.getMessage())
        );
        context.httpContext.response = responseFactory.accepted();
    }

    private void runAsync(ProcessContext context, Consumer<Object> onSuccess, Consumer<Throwable> onError) {
        UserId userId = context.userId;
        Thread.startVirtualThread(() -> {
            try (IServiceScope scope = serviceScopeFactory.createScope(userId)) {
                Object result = invokeMethod(context);
                if (onSuccess != null) {
                    onSuccess.accept(result);
                }
            } catch (Throwable t) {
                if (onError != null) {
                    onError.accept(t);
                } else {
                    t.printStackTrace(System.err);
                }
            }
        });
    }

    private Object invokeMethod(ProcessContext context) {
        Method method = context.endpointDescriptor.methodFunction();
        Object[] parameters = context.methodParameters.toArray();
        Class<?> declaringType = method.getDeclaringClass();

        try {
            if (Modifier.isStatic(method.getModifiers())) {
                return method.invoke(null, parameters);
            }
            Object instance = inversionOfControl.spawn(declaringType);
            return method.invoke(instance, parameters);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException runtime) {
                throw runtime;
            }
            if (cause instanceof Error error) {
                throw error;
            }
            throw new RuntimeException("Endpoint invocation failed", cause != null ? cause : e);
        } catch (IllegalAccessException e) {
            throw new RuntimeException("Cannot access endpoint method: " + method.getName(), e);
        }
    }

    private HttpResponse adaptResponse(Object result) {
        if (result == null) {
            return responseFactory.noContent();
        }
        if (result instanceof HttpResponse response) {
            return response;
        }
        return responseFactory.ok(result);
    }
}
