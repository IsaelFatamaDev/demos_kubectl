package pe.edu.vallegrande.productos.infrastructure.adapter.out.persistence;

import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import pe.edu.vallegrande.productos.domain.model.Producto;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface ProductoRepository extends ReactiveCrudRepository<Producto, Long> {

    Flux<Producto> findByActiveTrue();

    @Query("UPDATE productos SET stock = stock - :quantity WHERE id = :id AND stock >= :quantity RETURNING *")
    Mono<Producto> decreaseStock(Long id, Integer quantity);
}
