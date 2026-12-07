package com.dineaura.repository;

import com.dineaura.model.Otp;
import com.dineaura.model.enums.OtpPurpose;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

public interface OtpRepository extends MongoRepository<Otp, String> {
    Optional<Otp> findByEmailAndPurpose(String email, OtpPurpose purpose);
}
