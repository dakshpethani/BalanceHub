package com.balancehub.notification;

/** Internal transport only. Callers resolve the destination from the committed account. */
public interface OutboundMail {
    void sendEmail(String recipient,String subject,String body,String deliveryKey);

    default void sendEmail(String recipient,String subject,String body) {
        sendEmail(recipient,subject,body,java.util.UUID.randomUUID().toString());
    }
}
