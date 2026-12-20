package com.nativeverificationappbe.api.repos;

import com.nativeverificationappbe.api.models.VerificationRequestedDetailsEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RequestsRepo extends JpaRepository<VerificationRequestedDetailsEntity, Long> {
}
