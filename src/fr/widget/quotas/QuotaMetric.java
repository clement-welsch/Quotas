package fr.widget.quotas;

final class QuotaMetric {
    enum Unit { PERCENT, CREDITS, REQUESTS }
    enum Direction { USED, REMAINING }

    final String id;
    final int windowMinutes; // 0 for a calendar or unspecified window
    final double amount;
    final Double capacity;
    final Unit unit;
    final Direction direction;
    final long resetMillis; // 0 if the provider did not publish an actual deadline

    QuotaMetric(String id, int windowMinutes, double amount, Double capacity,
                Unit unit, Direction direction, long resetMillis) {
        this.id = id;
        this.windowMinutes = windowMinutes;
        this.amount = amount;
        this.capacity = capacity;
        this.unit = unit;
        this.direction = direction;
        this.resetMillis = resetMillis;
    }

    boolean hasAmount() {
        return Double.isFinite(amount) && amount >= 0;
    }

    Integer remainingPercent() {
        if (!hasAmount()) return null;
        Double total = unit == Unit.PERCENT ? Double.valueOf(100) : capacity;
        if (total == null || !Double.isFinite(total) || total <= 0 || amount > total) return null;
        double remaining = direction == Direction.USED ? total - amount : amount;
        return remaining == 0 ? 0 : Math.max(1, (int) Math.floor(unit == Unit.PERCENT ? remaining : (remaining / total) * 100));
    }

    boolean hasResetTime() {
        return resetMillis > 0;
    }
}
