package pe.edu.vallegrande.productos.application.port.in;

import pe.edu.vallegrande.productos.domain.model.Producto;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface IProductoServicePort {
    Flux<Producto> findAll();
    Mono<Producto> findById(Long id);
    Mono<Producto> create(Producto product);
    Mono<Producto> update(Long id, Producto product);
    Mono<Void> delete(Long id);
    Mono<Producto> decreaseStock(Long id, Integer quantity);
}
