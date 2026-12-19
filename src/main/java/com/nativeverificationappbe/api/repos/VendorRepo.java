package com.nativeverificationappbe.api.repos;

import com.nativeverificationappbe.api.models.VendorEntity;
import com.nativeverificationappbe.api.models.VerificationRequestedDetailsEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface VendorRepo extends JpaRepository<VendorEntity, Long> {

    @Query("SELECT v FROM VerificationRequestedDetailsEntity v JOIN FETCH v.vendor WHERE v.userAccountId = :userId AND v.id = (SELECT MAX(v2.id) FROM VerificationRequestedDetailsEntity v2 WHERE v2.userAccountId = :userId)")
    Optional<VerificationRequestedDetailsEntity> findRequestByUserId(@Param("userId") Long userId);

}
