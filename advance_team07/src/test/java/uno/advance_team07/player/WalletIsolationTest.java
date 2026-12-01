package uno.advance_team07.player;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import uno.advance_team07.auth.AuthService;

@SpringBootTest
@AutoConfigureMockMvc
class WalletIsolationTest {

  @Autowired
  private AuthService authService;

  @Autowired
  private PlayerMapper playerMapper;

  @Autowired
  private MockMvc mockMvc;

  @Test
  void 二人のユーザーの所持金をDBから再取得しても混同されない() {
    String usernameA = "wallet-isolation-user-a";
    String usernameB = "wallet-isolation-user-b";

    assertThat(authService.register(usernameA, "password")).isTrue();
    assertThat(authService.register(usernameB, "password")).isTrue();
    assertThat(playerMapper.findByUsername(usernameA).getBalance()).isEqualTo(200);
    assertThat(playerMapper.findByUsername(usernameB).getBalance()).isEqualTo(200);

    assertThat(playerMapper.updateBalance(usernameA, 350)).isEqualTo(1);
    assertThat(playerMapper.updateBalance(usernameB, 500)).isEqualTo(1);

    Player reloadedA = playerMapper.findByUsername(usernameA);
    Player reloadedB = playerMapper.findByUsername(usernameB);

    assertThat(reloadedA.getUsername()).isEqualTo(usernameA);
    assertThat(reloadedA.getBalance()).isEqualTo(350);
    assertThat(reloadedB.getUsername()).isEqualTo(usernameB);
    assertThat(reloadedB.getBalance()).isEqualTo(500);
  }

  @Test
  void ログアウト後に再ログインしても各ユーザーの所持金が保持される() throws Exception {
    String usernameA = "wallet-relogin-user-a";
    String usernameB = "wallet-relogin-user-b";

    assertThat(authService.register(usernameA, "password")).isTrue();
    assertThat(authService.register(usernameB, "password")).isTrue();
    assertThat(playerMapper.updateBalance(usernameA, 350)).isEqualTo(1);
    assertThat(playerMapper.updateBalance(usernameB, 500)).isEqualTo(1);

    assertBalanceAfterLogoutAndLogin(usernameA, 350);
    assertBalanceAfterLogoutAndLogin(usernameB, 500);
  }

  private void assertBalanceAfterLogoutAndLogin(String username, int balance) throws Exception {
    MvcResult loginResult = mockMvc.perform(post("/login")
        .param("username", username)
        .param("password", "password"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("<span>" + balance + "</span>")))
        .andReturn();

    MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession(false);
    assertThat(session).isNotNull();

    mockMvc.perform(post("/logout").session(session))
        .andExpect(status().is3xxRedirection());

    mockMvc.perform(post("/login")
        .param("username", username)
        .param("password", "password"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("<span>" + balance + "</span>")));
  }
}
