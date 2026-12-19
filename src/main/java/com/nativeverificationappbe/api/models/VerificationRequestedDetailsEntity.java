package com.nativeverificationappbe.api.models;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Entity
@Table(name = "vendor_requests")
public class VerificationRequestedDetailsEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, nullable = false)
    private String internalRequestId;

    @Column(nullable = false)
    private Long userAccountId;

    private String vendorTransactionId;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(
            name = "verification_request_items",
            joinColumns = @JoinColumn(name = "verification_request_id")
    )
    @Enumerated(EnumType.STRING)
    @Column(name = "request_item")
    private List<RequestList> vendorRequestList = new ArrayList<>();

    private LocalDateTime createdAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vendor_id")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private VendorEntity vendor;
}
