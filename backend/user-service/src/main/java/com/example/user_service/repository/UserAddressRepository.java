package com.example.user_service.repository;
import com.example.user_service.entity.UserAddressEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
public interface UserAddressRepository extends JpaRepository<UserAddressEntity, UUID> {
 List<UserAddressEntity> findAllByUser_Id(UUID userId);
 Optional<UserAddressEntity> findByIdAndUser_Id(UUID id, UUID userId);
}

