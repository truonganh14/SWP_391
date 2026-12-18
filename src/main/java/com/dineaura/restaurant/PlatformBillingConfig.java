package com.dineaura.restaurant;

import lombok.RequiredArgsConstructor;
import org.bson.Document;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

/**
 * Tai khoan nhan tien mua goi cua nen tang. ADMIN cau hinh trong DB (collection platform_settings, _id "billing");
 * neu chua cau hinh thi dung bien moi truong PLATFORM_BILLING_* (tuong thich nguoc). Khong luu khoa bi mat nao o day:
 * khoa webhook Casso van doc tu PLATFORM_BILLING_CASSO_SECRET.
 */
@Service
@RequiredArgsConstructor
public class PlatformBillingConfig {
    static final String COLLECTION = "platform_settings";
    static final String ID = "billing";

    private final MongoTemplate mongo;

    @Value("${PLATFORM_BILLING_BANK_BIN:}")
    private String envBankBin;
    @Value("${PLATFORM_BILLING_ACCOUNT_NUMBER:}")
    private String envAccountNumber;
    @Value("${PLATFORM_BILLING_ACCOUNT_NAME:}")
    private String envAccountName;
    @Value("${PLATFORM_BILLING_CASSO_SECRET:}")
    private String envSecret;

    public record Settings(String bankBin, String accountNumber, String accountName, String source) {
        public boolean configured() {
            return bankBin != null && bankBin.matches("[0-9]{6}") && accountNumber != null
                    && accountNumber.matches("[0-9]{6,20}") && accountName != null && !accountName.isBlank();
        }
    }

    public Settings effective() {
        Document doc = mongo.findOne(query(where("_id").is(ID)), Document.class, COLLECTION);
        if (doc != null) {
            Settings db = new Settings(doc.getString("bankBin"), doc.getString("accountNumber"),
                    doc.getString("accountName"), "database");
            if (db.configured()) return db;
        }
        return new Settings(envBankBin, envAccountNumber, envAccountName, "environment");
    }

    public Settings save(String bankBin, String accountNumber, String accountName, String adminId) {
        Settings settings = new Settings(bankBin, accountNumber, accountName, "database");
        mongo.save(new Document("_id", ID).append("bankBin", bankBin).append("accountNumber", accountNumber)
                .append("accountName", accountName).append("updatedBy", adminId).append("updatedAt", Instant.now()),
                COLLECTION);
        return settings;
    }

    public boolean cassoWebhookConfigured() {
        return envSecret != null && !envSecret.isBlank();
    }
}
