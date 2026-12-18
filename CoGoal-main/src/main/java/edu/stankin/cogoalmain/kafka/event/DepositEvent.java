package edu.stankin.cogoalmain.kafka.event;

import edu.stankin.cogoalmain.db.entity.States.DepositStatus;
import edu.stankin.cogoalmain.db.repo.DepositRepository;
import jakarta.validation.constraints.*;

public record DepositEvent(@NotNull @Min(1) @Max(1) Integer schemaVersion,
                           @NotNull @Positive Long depositId, @NotNull @Positive Long pactId,
                           @NotNull @Positive Long userId, Long charityId,
                           @NotNull @Pattern(regexp = "[0-9]{1,17}\\.[0-9]{2}") String amount,
                           @NotNull @Pattern(regexp = "RUB") String currency,
                           @NotNull DepositStatus status, @Size(max=255) String paymentId) {
    public static DepositEvent from(DepositRepository.Pending task) {
        return new DepositEvent(1, task.getDepositId(), task.getPactId(), task.getUserId(), task.getCharityId(),
                task.getAmount().toPlainString(), "RUB", task.getStatus(), task.getPaymentId());
    }
}
