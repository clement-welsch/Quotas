package fr.widget.quotas;

public final class QuotaZeroPlateauTest {
  public static void main(String[] args) {
    QuotaHistory.Point first = QuotaHistory.Point.of(100, 400, 0);
    QuotaHistory.Point next = QuotaHistory.Point.of(250, 400, 0);
    QuotaHistory.Point refilled = QuotaHistory.Point.of(425, 900, 97);
    QuotaHistory.Point newZero = QuotaHistory.Point.of(425, 900, 0);
    QuotaHistory.Point unexpectedRise = QuotaHistory.Point.of(300, 400, 32);
    QuotaHistory.Point differentUnconfirmed = QuotaHistory.Point.of(375, 900, 100);
    check(QuotaHistory.repeatedZero(first, next), "same-window zero");
    check(!QuotaHistory.repeatedZero(first, newZero), "distinct zero windows");
    check(!QuotaHistory.repeatedZero(first, unexpectedRise), "positive value in same window");
    check(QuotaHistory.zeroPlateauEnd(next, refilled) == 400, "confirmed reset with already-consumed quota");
    check(QuotaHistory.zeroPlateauEnd(next, newZero) == 400, "confirmed new zero window");
    check(QuotaHistory.zeroPlateauEnd(next, differentUnconfirmed) == 0, "timestamp ahead of last reading");
    check(QuotaHistory.zeroPlateauEnd(next, null) == 0, "no confirmation");
    check(QuotaHistory.zeroPlateauEnd(unexpectedRise, refilled) == 0, "positive end of previous window");
    check(QuotaHistory.zeroPlateauEnd(null, refilled) == 0, "missing earlier reading");
    System.out.println("9 zero plateau cases passed");
  }
  private static void check(boolean yes, String reason) {
    if (!yes) throw new AssertionError(reason);
  }
}
