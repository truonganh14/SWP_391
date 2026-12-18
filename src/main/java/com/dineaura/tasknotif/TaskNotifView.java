package com.dineaura.tasknotif;

import java.time.Instant;

public record TaskNotifView(String id, TaskNotifType type, String title, String description, String link, String refId,
                            String branchId, String branchName, boolean isTaken, String takenByName,
                            Instant createdAt) {
}
