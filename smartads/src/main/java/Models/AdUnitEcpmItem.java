package Models;

/**
 * Represents a preloaded ad unit configuration along with its floor priority / eCPM score.
 * Lower index in server arrays implies higher floor eCPM when explicit eCPM is omitted.
 */
public class AdUnitEcpmItem implements Comparable<AdUnitEcpmItem> {
    private final String adUnitId;
    private final double ecpm;
    private final int orderIndex;

    public AdUnitEcpmItem(String adUnitId, double ecpm, int orderIndex) {
        this.adUnitId = adUnitId;
        this.ecpm = ecpm;
        this.orderIndex = orderIndex;
    }

    public String getAdUnitId() {
        return adUnitId;
    }

    public double getEcpm() {
        return ecpm;
    }

    public int getOrderIndex() {
        return orderIndex;
    }

    @Override
    public int compareTo(AdUnitEcpmItem other) {
        int cmp = Double.compare(other.ecpm, this.ecpm);
        if (cmp != 0) {
            return cmp;
        }
        return Integer.compare(this.orderIndex, other.orderIndex);
    }
}
