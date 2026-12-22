package uno.advance_team07.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import uno.advance_team07.player.Player;

class BalanceAccessPolicyTest {

  private final BalanceAccessPolicy policy = new BalanceAccessPolicy();

  @ParameterizedTest
  @ValueSource(strings = { "/waiting-room", "/waiting-room/join", "/waiting-room/events", "/game", "/game/start",
      "/game/action" })
  void 所持金0以下で利用中のユーザは待機部屋とポーカーへのアクセスで救済ページへ誘導される(String path) {
    assertThat(policy.evaluate(new Player("alice", 0, true), path))
        .isEqualTo(BalanceAccessPolicy.Decision.redirectTo("/rescue"));
    assertThat(policy.evaluate(-10, true, path))
        .isEqualTo(BalanceAccessPolicy.Decision.redirectTo("/rescue"));
  }

  @ParameterizedTest
  @ValueSource(strings = { "/rescue", "/rescue/", "/rescue/result" })
  void 所持金0以下で利用中のユーザは救済ページへのアクセスが許可される(String path) {
    BalanceAccessPolicy.Decision zeroDecision = policy.evaluate(new Player("alice", 0, true), path);
    BalanceAccessPolicy.Decision negativeDecision = policy.evaluate(-10, true, path);

    assertThat(zeroDecision.isAllowed()).isTrue();
    assertThat(negativeDecision.isAllowed()).isTrue();
  }

  @ParameterizedTest
  @ValueSource(strings = { "/waiting-room", "/waiting-room/leave", "/game", "/game/state" })
  void 所持金1以上で利用中のユーザは待機部屋とポーカーへのアクセスが許可される(String path) {
    assertThat(policy.evaluate(new Player("bob", 1, true), path).isAllowed()).isTrue();
    assertThat(policy.evaluate(200, true, path).isAllowed()).isTrue();
  }

  @ParameterizedTest
  @ValueSource(strings = { "/rescue", "/rescue/", "/rescue/result" })
  void 所持金1以上で利用中のユーザは救済ページへのアクセスで待機部屋へ誘導される(String path) {
    assertThat(policy.evaluate(new Player("bob", 1, true), path))
        .isEqualTo(BalanceAccessPolicy.Decision.redirectTo("/waiting-room"));
    assertThat(policy.evaluate(200, true, path))
        .isEqualTo(BalanceAccessPolicy.Decision.redirectTo("/waiting-room"));
  }

  @ParameterizedTest
  @ValueSource(strings = { "/waiting-room", "/waiting-room/join", "/game", "/game/action", "/rescue", "/rescue/",
      "/rescue/result" })
  void 利用停止状態のユーザは制限対象パスすべてで利用停止画面へ誘導される(String path) {
    assertThat(policy.evaluate(new Player("carol", 0, false), path))
        .isEqualTo(BalanceAccessPolicy.Decision.redirectTo("/suspended"));
    assertThat(policy.evaluate(-5, false, path))
        .isEqualTo(BalanceAccessPolicy.Decision.redirectTo("/suspended"));
    assertThat(policy.evaluate(100, false, path))
        .isEqualTo(BalanceAccessPolicy.Decision.redirectTo("/suspended"));
  }

  @ParameterizedTest
  @ValueSource(strings = { "/", "/login", "/register", "/logout", "/wallet", "/suspended", "/debugger", "/h2-console",
      "/game-extra", "/waiting-room-extra", "/rescue-info" })
  void 制限対象外のパスはユーザ状態に関わらず許可される(String path) {
    assertThat(policy.evaluate(200, true, path).isAllowed()).isTrue();
    assertThat(policy.evaluate(0, true, path).isAllowed()).isTrue();
    assertThat(policy.evaluate(0, false, path).isAllowed()).isTrue();
  }

  @Test
  void applicationPropertiesでH2コンソールの外部接続が有効になっている() throws IOException {
    Properties properties = new Properties();
    try (InputStream stream = getClass().getResourceAsStream("/application.properties")) {
      assertThat(stream).isNotNull();
      properties.load(stream);
    }

    assertThat(properties.getProperty("spring.h2.console.enabled")).isEqualTo("true");
    assertThat(properties.getProperty("spring.h2.console.settings.web-allow-others")).isEqualTo("true");
  }
}
