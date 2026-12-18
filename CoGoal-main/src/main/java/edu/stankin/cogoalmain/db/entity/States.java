package edu.stankin.cogoalmain.db.entity;

public final class States {
    private States() {}

    public enum GoalStatus { ACTIVE, COMPLETED, CANCELLED }
    public enum Visibility { PUBLIC, INVITE_PENDING, IN_PACT }
    public enum PactStatus { FORMING, AWAITING_DEPOSITS, ACTIVE, COMPLETED, CANCELLED }
    public enum MemberStatus { ACTIVE, COMPLETED, FAILED, LEFT }
    public enum Kind { INVITE, JOIN_REQUEST }
    public enum InvitationStatus { PENDING, ACCEPTED, DECLINED, EXPIRED }
    public enum ReportStatus { PENDING, APPROVED, REJECTED, AUTO_APPROVED }
    public enum ProofType { FILE, LINK, TEXT }
    public enum DepositStatus {
        PENDING_PAYMENT("Ожидает оплаты"), PAID("Залог внесён"),
        REFUND_PENDING("Ожидается возврат"), REFUNDED("Залог возвращён"),
        CHARITY_TRANSFER_PENDING("Подлежит перечислению в фонд"),
        TRANSFERRED_TO_CHARITY("Перечислен в фонд"), FAILED("Ошибка операции");

        public final String label;
        DepositStatus(String label) { this.label = label; }
    }
}
