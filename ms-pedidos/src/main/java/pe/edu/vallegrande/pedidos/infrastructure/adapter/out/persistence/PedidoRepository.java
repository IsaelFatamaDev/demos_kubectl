package pe.edu.vallegrande.pedidos.infrastructure.adapter.out.persistence;

import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import pe.edu.vallegrande.pedidos.domain.model.Pedido;

public interface PedidoRepository extends ReactiveCrudRepository<Pedido, Long> {
}
