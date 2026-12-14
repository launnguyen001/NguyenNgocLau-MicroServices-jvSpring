package com.example.shipping_service.repository;


import com.example.shipping_service.entity.ShippingQuoteEntity;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
public interface ShippingQuoteRepository extends JpaRepository<ShippingQuoteEntity, UUID> {
  Optional<ShippingQuoteEntity> findByIdAndCustomerId(UUID id, UUID customerId);
}
