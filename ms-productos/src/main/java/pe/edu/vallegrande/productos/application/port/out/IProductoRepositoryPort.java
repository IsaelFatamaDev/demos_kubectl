package pe.edu.vallegrande.productos.application.port.out;

import pe.edu.vallegrande.productos.domain.model.Producto;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface IProductoRepositoryPort {
    Flux<Producto> findAllActive();
    Mono<Producto> findById(Long id);
    Mono<Producto> save(Producto product);
    Mono<Producto> decreaseStock(Long id, Integer quantity);
}
