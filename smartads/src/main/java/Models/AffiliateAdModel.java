package Models;

/**
 * Holds rotated affiliate native ad creative assets from remote config.
 */
public class AffiliateAdModel {
    private final String logoUrl;
    private final String headline;
    private final String subtext;
    private final String buttonText;
    private final String linkUrl;

    public AffiliateAdModel(
            String logoUrl,
            String headline,
            String subtext,
            String buttonText,
            String linkUrl
    ) {
        this.logoUrl = logoUrl;
        this.headline = headline;
        this.subtext = subtext;
        this.buttonText = buttonText;
        this.linkUrl = linkUrl;
    }

    public String getLogoUrl() {
        return logoUrl;
    }

    public String getHeadline() {
        return headline;
    }

    public String getSubtext() {
        return subtext;
    }

    public String getButtonText() {
        return buttonText;
    }

    public String getLinkUrl() {
        return linkUrl;
    }

    public boolean isValid() {
        return linkUrl != null && !linkUrl.trim().isEmpty()
                && headline != null && !headline.trim().isEmpty();
    }
}
