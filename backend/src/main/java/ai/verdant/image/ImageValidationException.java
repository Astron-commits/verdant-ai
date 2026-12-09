package ai.verdant.image;

import java.util.List;

public class ImageValidationException extends RuntimeException {
    private final List<String> problems;

    public ImageValidationException(List<String> problems) {
        super(String.join(" ", problems));
        this.problems = problems;
    }

    public List<String> getProblems() {
        return problems;
    }
}
