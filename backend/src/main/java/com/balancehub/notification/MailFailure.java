package com.balancehub.notification;

/** Safe to persist and log. Provider exceptions can include recipients or message text. */
public final class MailFailure {
    private MailFailure() {}
    public static final class Provider extends RuntimeException {
        private final boolean retry;
        public Provider(String reason,boolean retry) {
            super(reason);
            this.retry=retry;
        }
    }
    public static boolean retryable(Throwable failure) {
        return !(failure instanceof Provider provider) || provider.retry;
    }
    public static String reason(Throwable failure) {
        if(failure instanceof Provider provider) return provider.getMessage();
        for(int i=0;i<8 && failure!=null;i++,failure=failure.getCause()) {
            if(failure instanceof org.springframework.mail.MailAuthenticationException ||
                    failure instanceof jakarta.mail.AuthenticationFailedException) return "AUTH";
            if(failure instanceof javax.net.ssl.SSLException) return "TLS";
            if(failure instanceof java.net.SocketTimeoutException ||
                    failure instanceof java.net.http.HttpTimeoutException) return "TIMEOUT";
            if(failure instanceof java.net.ConnectException || failure instanceof java.net.UnknownHostException) return "CONNECTION";
            if(failure instanceof IllegalArgumentException || failure instanceof jakarta.mail.SendFailedException) return "ADDRESS";
        }
        return "TRANSPORT";
    }
}
