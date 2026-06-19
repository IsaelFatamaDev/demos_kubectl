package pe.edu.vallegrande.pedidos.application.port.out;

import pe.edu.vallegrande.pedidos.domain.model.Producto;
import reactor.core.publisher.Mono;

public interface IProductoClientPort {
    Mono<Producto> findById(Long id);
    Mono<Producto> decreaseStock(Long id, Integer quantity);
}
