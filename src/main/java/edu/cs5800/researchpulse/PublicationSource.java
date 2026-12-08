package edu.cs5800.researchpulse;

import java.util.List;

interface PublicationSource {
    List<Publication> fetch(WorkSearch q) throws SourceFailure;
}

class SourceFailure extends Exception {
    final boolean retryable;
    SourceFailure(String reason, boolean retryable) { super(reason); this.retryable = retryable; }
}

final class RetryingPublicationSource implements PublicationSource {
    private final PublicationSource delegate;
    private final long delayMs;
    RetryingPublicationSource(PublicationSource delegate, long delayMs) {
        this.delegate = delegate;
        this.delayMs = delayMs;
    }
    public List<Publication> fetch(WorkSearch q) throws SourceFailure {
        for (int attempt = 1; ; attempt++) {
            try { return delegate.fetch(q); }
            catch (SourceFailure e) {
                if (!e.retryable || attempt >= 3) throw e;
                try { Thread.sleep(attempt * delayMs); }
                catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new SourceFailure("Worker interrupted.", false);
                }
            }
        }
    }
}
