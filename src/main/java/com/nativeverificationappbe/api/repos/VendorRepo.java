package com.nativeverificationappbe.api.repos;

import com.nativeverificationappbe.api.models.VendorEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VendorRepo extends JpaRepository<VendorEntity, Long>{
}
