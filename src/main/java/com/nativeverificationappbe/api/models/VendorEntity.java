package com.nativeverificationappbe.api.models;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Entity
@Table(name = "vendors")
public class VendorEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "vendor_seq")
    @SequenceGenerator(
            name = "vendor_seq",
            sequenceName = "vendor_sequence",
            initialValue = 100000,
            allocationSize = 1
    )

    private Long vendorId;
    @Column(unique = true)
    private String vendorName;
    private Boolean verified;
    private String apikey;

}
