package br.ufrn.dimap.api_gateway.hosting;

import br.ufrn.dimap.annotations.configuration.ConfigurationProperties;
import br.ufrn.dimap.api_gateway.configs.ServiceDiscoveryConsumerConfig;
import br.ufrn.dimap.api_gateway.managers.IServicesManager;
import br.ufrn.dimap.api_gateway.managers.ServicesManager;
import br.ufrn.dimap.api_gateway.services.ApiGatewayService;
import br.ufrn.dimap.api_gateway.services.IApiGatewayService;
import br.ufrn.dimap.api_gateway.transport.IRedirectProtocol;
import br.ufrn.dimap.configuration.sources.EnvConfigurationSource;
import br.ufrn.dimap.factories.HttpRequestFactory;
import br.ufrn.dimap.factories.HttpResponseFactory;
import br.ufrn.dimap.hosting.IAlienAppBuilder;
import br.ufrn.dimap.hosting.IAlienModule;
import br.ufrn.dimap.options.HttpMessageOptions;
import br.ufrn.dimap.serializers.JsonBodySerializer;
import br.ufrn.dimap.serializers.TextBodySerializer;
import br.ufrn.dimap.service_discovery.configs.ServiceDiscoveryConfig;
import br.ufrn.dimap.service_discovery.transport.IDiscoveryProtocol;
import br.ufrn.dimap.types.HttpVersion;

import java.util.List;
import java.util.Objects;

/**
 * Configures the API gateway discovery consumer, redirect protocol, load-balancing manager,
 * and dynamic routing service.
 */
public class ApiGatewayModule implements IAlienModule {

    private final Class<? extends IDiscoveryProtocol> discoveryProtocolType;
    private final Class<? extends IRedirectProtocol> redirectProtocolType;

    public ApiGatewayModule(
            Class<? extends IDiscoveryProtocol> discoveryProtocolType,
            Class<? extends IRedirectProtocol> redirectProtocolType
    ) {
        this.discoveryProtocolType = discoveryProtocolType;
        this.redirectProtocolType = redirectProtocolType;
    }

    @Override
    public void configure(IAlienAppBuilder builder) {
        builder.getConfiguration().addSource(new EnvConfigurationSource());

        ConfigurationProperties annotation = ServiceDiscoveryConsumerConfig.class
                .getAnnotation(ConfigurationProperties.class);
        String prefix = annotation != null && !annotation.prefix().isBlank() ? annotation.prefix() : null;
        builder.getServices().registerConfig(
                ServiceDiscoveryConsumerConfig.class,
                builder.getConfiguration(),
                prefix
        );
        builder.getServices().registerConfig(
                ServiceDiscoveryConfig.class,
                ServiceDiscoveryConsumerConfig.class,
                builder.getConfiguration(),
                prefix
        );

        builder.getServices().registerEternal(IDiscoveryProtocol.class, discoveryProtocolType);
        builder.getServices().registerEternal(IRedirectProtocol.class, redirectProtocolType);
        builder.getServices().registerEternal(IServicesManager.class, ServicesManager.class);
        builder.getServices().registerEternal(IApiGatewayService.class, ApiGatewayService.class);

        builder.addHostedServices(ApiGatewayConsumeDiscoveryHosted.class);
    }
}
