package uno.advance_team07.rescue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import uno.advance_team07.player.Player;
import uno.advance_team07.player.PlayerMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Import(RescueFlowTest.LotteryTestConfiguration.class)
class RescueFlowTest {

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private PlayerMapper playerMapper;

  @Autowired
  private FixedLottery lottery;

  @BeforeEach
  void resetLottery() {
    lottery.setRoll(0);
  }

  @Test
  void 抽選成功後に再実行しても残高と利用状態は変わらない() throws Exception {
    TestUser testUser = createLoggedInUser(0);

    mockMvc.perform(post("/rescue").session(testUser.session()))
        .andExpect(status().isOk())
        .andExpect(view().name("rescue-result"))
        .andExpect(content().string(containsString("成功しました。所持金が100になりました。")));

    Player afterSuccess = playerMapper.findByUsername(testUser.username());
    assertThat(afterSuccess.getBalance()).isEqualTo(100);
    assertThat(afterSuccess.isActive()).isTrue();

    mockMvc.perform(post("/rescue").session(testUser.session()))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/waiting-room"));

    Player afterRetry = playerMapper.findByUsername(testUser.username());
    assertThat(afterRetry.getBalance()).isEqualTo(100);
    assertThat(afterRetry.isActive()).isTrue();
  }

  @Test
  void 抽選失敗後は利用停止になり再アクセスでも挑戦できない() throws Exception {
    TestUser testUser = createLoggedInUser(-25);
    lottery.setRoll(1);

    mockMvc.perform(post("/rescue").session(testUser.session()))
        .andExpect(status().isOk())
        .andExpect(view().name("rescue-result"))
        .andExpect(content().string(containsString("失敗しました。")))
        .andExpect(content().string(containsString("利用停止のため、ポーカーと救済ページを操作できません。")));

    Player afterFailure = playerMapper.findByUsername(testUser.username());
    assertThat(afterFailure.getBalance()).isEqualTo(-25);
    assertThat(afterFailure.isActive()).isFalse();

    mockMvc.perform(get("/rescue").session(testUser.session()))
        .andExpect(status().isOk())
        .andExpect(view().name("rescue"))
        .andExpect(content().string(containsString("disabled=\"disabled\"")))
        .andExpect(content().string(containsString("利用停止のため、ポーカーと救済ページを操作できません。")));

    mockMvc.perform(post("/rescue").session(testUser.session()))
        .andExpect(status().isOk())
        .andExpect(view().name("rescue-result"))
        .andExpect(content().string(containsString("利用停止のため、ポーカーと救済ページを操作できません。")));

    Player afterRetry = playerMapper.findByUsername(testUser.username());
    assertThat(afterRetry.getBalance()).isEqualTo(-25);
    assertThat(afterRetry.isActive()).isFalse();
  }

  @Test
  void 所持金が1以上ならGETで待機部屋へ遷移してDB状態は変わらない() throws Exception {
    TestUser testUser = createLoggedInUser(1);

    mockMvc.perform(get("/rescue").session(testUser.session()))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/waiting-room"));

    Player unchanged = playerMapper.findByUsername(testUser.username());
    assertThat(unchanged.getBalance()).isEqualTo(1);
    assertThat(unchanged.isActive()).isTrue();
  }

  private TestUser createLoggedInUser(int balance) throws Exception {
    String username = "rescue-flow-" + UUID.randomUUID();

    mockMvc.perform(post("/register")
        .param("username", username)
        .param("password", "password"))
        .andExpect(status().isOk());

    MvcResult loginResult = mockMvc.perform(post("/login")
        .param("username", username)
        .param("password", "password"))
        .andExpect(status().isOk())
        .andReturn();

    MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession(false);
    assertThat(session).isNotNull();
    assertThat(playerMapper.updateBalance(username, balance)).isEqualTo(1);

    return new TestUser(username, session);
  }

  private record TestUser(String username, MockHttpSession session) {
  }

  @TestConfiguration(proxyBeanMethods = false)
  static class LotteryTestConfiguration {

    @Bean
    @Primary
    FixedLottery fixedLottery() {
      return new FixedLottery();
    }
  }

  static class FixedLottery implements RescueRule.Lottery {

    private final AtomicInteger roll = new AtomicInteger();

    void setRoll(int value) {
      roll.set(value);
    }

    @Override
    public int draw(int bound) {
      if (bound != RescueRule.LOTTERY_BOUND) {
        throw new IllegalArgumentException("想定外の抽選範囲です: " + bound);
      }
      return roll.get();
    }
  }
}
