package com.unilink.server.config;

import jakarta.websocket.server.ServerEndpointConfig;
import org.springframework.context.ApplicationContext;

public class SpringEndpointConfigurator extends ServerEndpointConfig.Configurator {

    private static volatile ApplicationContext applicationContext;

    static void setApplicationContext(ApplicationContext context) {
        applicationContext = context;
    }

    @Override
    public <T> T getEndpointInstance(Class<T> endpointClass) throws InstantiationException {
        ApplicationContext context = applicationContext;
        if (context == null) {
            throw new InstantiationException("Spring context is not ready");
        }
        return context.getBean(endpointClass);
    }
}
