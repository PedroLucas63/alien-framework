package br.ufrn.dimap.invocation;

import br.ufrn.dimap.factories.HttpRequestFactory;
import br.ufrn.dimap.network.HttpConnection;
import br.ufrn.dimap.pipeline.types.ProcessContext;
import br.ufrn.dimap.types.HttpHeaders;
import br.ufrn.dimap.types.HttpRequest;

import java.io.IOException;
import java.util.Objects;

public class ResultCallbackHandler implements IResultCallbackHandler {
    private final HttpRequestFactory requestFactory;

    public ResultCallbackHandler(HttpRequestFactory requestFactory) {
        this.requestFactory = requestFactory;
    }

    @Override
    public void handle(ProcessContext context, Object result) {
        HttpRequest request = Objects.requireNonNull(context.httpContext.request, "HTTP Request cannot be null");
        Object response = Objects.requireNonNull(result, "Result cannot be null");

        HttpHeaders headers = request.getHeaders();
        String name = headers.get("X-Callback-Name");
        int port = Integer.parseInt(headers.get("X-Callback-Port"));
        String path = headers.get("X-Callback-Path");

        try (HttpConnection connection = new HttpConnection(name, port)) {
            HttpRequest messageToSend = requestFactory.post(path, response);
            connection.send(messageToSend);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}
