package live.krikbuzz.dto;

public record PredictionRequest(int innings, int over, String bucket, Integer round) {}
