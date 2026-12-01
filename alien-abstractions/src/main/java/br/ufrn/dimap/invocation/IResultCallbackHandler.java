package br.ufrn.dimap.invocation;

import br.ufrn.dimap.pipeline.types.ProcessContext;

public interface IResultCallbackHandler {
    void handle(ProcessContext context, Object result);
}
