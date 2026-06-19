package pe.edu.vallegrande.pedidos.application.service;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import pe.edu.vallegrande.pedidos.application.port.in.IPedidoServicePort;
import pe.edu.vallegrande.pedidos.application.port.out.IPedidoRepositoryPort;
import pe.edu.vallegrande.pedidos.application.port.out.IProductoClientPort;
import pe.edu.vallegrande.pedidos.domain.model.Pedido;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class PedidoService implements IPedidoServicePort {

    private final IPedidoRepositoryPort repositoryPort;
    private final IProductoClientPort productoClientPort;

    @Override
    public Flux<Pedido> findAll() {
        return repositoryPort.findAll();
    }

    @Override
    public Mono<Pedido> findById(Long id) {
        return repositoryPort.findById(id)
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found")));
    }

    @Override
    public Mono<Pedido> create(Pedido order) {
        return productoClientPort.findById(order.getProductId())
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found")))
                .flatMap(product -> {
                    if (product.getStock() < order.getQuantity()) {
                        return Mono.error(new ResponseStatusException(HttpStatus.BAD_REQUEST, "Insufficient stock"));
                    }
                    return productoClientPort.decreaseStock(product.getId(), order.getQuantity())
                            .flatMap(updated -> {
                                order.setTotal(product.getPrice() * order.getQuantity());
                                order.setStatus("CONFIRMED");
                                order.setDate(LocalDateTime.now());
                                return repositoryPort.save(order);
                            });
                });
    }

    @Override
    public Mono<Pedido> cancel(Long id) {
        return findById(id)
                .flatMap(order -> {
                    order.setStatus("CANCELLED");
                    return repositoryPort.save(order);
                });
    }
}
