package br.ufrn.dimap.transport;

@FunctionalInterface
public interface IBeamProtocolFactory {
    IBeamProtocol create(IBeamDispatcher dispatcher, int port);
}
