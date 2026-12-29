package it.gameplayer;

public final class ReleaseVersionTest {
  private static void check(boolean value) {
    if (!value) throw new AssertionError();
  }

  public static void main(String[] args) {
    check(ReleaseVersion.newer("v0.1.10", "0.1.9"));
    check(ReleaseVersion.newer("v0.10.0", "0.9.99"));
    check(ReleaseVersion.newer("v1.0.0", "0.99.99"));
    check(!ReleaseVersion.newer("v0.1.26", "0.1.27"));
    check(!ReleaseVersion.newer("v0.1.27", "0.1.27"));
    check(!ReleaseVersion.newer("v1.0.0", "unavailable"));
    for (String invalid :
        new String[] {
          null, "", "1.0.0", "v2", "v2.0.0-beta", "v2.0.0/..", "v2.0.0?download=1",
          "v2.00.0", "v999999999999999999999.0.0"
        }) {
      check(!ReleaseVersion.validTag(invalid));
      check(!ReleaseVersion.newer(invalid, "0.1.27"));
    }
    check(ReleaseVersion.apk("v1.2.3").equals(
        "https://github.com/MiLattanzio/Game-Player/releases/download/v1.2.3/GamePlayer-v1.2.3.apk"));
    long day = 86_400_000L;
    check(ReleaseVersion.due(day, 0));
    check(!ReleaseVersion.due(day, 1));
    check(ReleaseVersion.due(day + 1, 1));
    check(ReleaseVersion.due(day, day + 1));
    System.out.println("Release version, download URL and daily check tests passed");
  }
}
