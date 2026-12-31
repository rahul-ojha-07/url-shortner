package in.rahulojha.urlshortner.exception;

public final class AliasConflictException extends RuntimeException {
    public AliasConflictException() {
        super("This alias is already taken. Choose another alias.");
    }
}
