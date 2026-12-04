package com.example.user_service.repository;
import com.example.user_service.entity.SellerMembershipEntity;
import com.example.user_service.entity.SellerMembershipId;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;
public interface SellerMembershipRepository extends JpaRepository<SellerMembershipEntity, SellerMembershipId> {
 List<SellerMembershipEntity> findAllByUser_Id(UUID userId);
}

