package uno.advance_team07.rescue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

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
import org.springframework.test.web.servlet.MockMvc;

import uno.advance_team07.player.Player;
import uno.advance_team07.player.PlayerMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Import(RescueViewTest.LotteryTestConfiguration.class)
class RescueViewTest {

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
  void 未ログインならGETとPOSTの両方でログイン画面へ遷移する() throws Exception {
    mockMvc.perform(get("/rescue"))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/login"));

    mockMvc.perform(post("/rescue"))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/login"));
  }

  @Test
  void 所持金が正の利用中ユーザは待機部屋へ遷移する() throws Exception {
    TestUser testUser = createUser(1, true);

    mockMvc.perform(get("/rescue").with(user(testUser.username())))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/waiting-room"));
  }

  @Test
  void 成功時は所持金100と待機部屋への導線を結果画面に表示する() throws Exception {
    TestUser testUser = createUser(0, true);

    mockMvc.perform(get("/rescue").with(user(testUser.username())))
        .andExpect(status().isOk())
        .andExpect(view().name("rescue"))
        .andExpect(content().string(containsString("action=\"/rescue\"")))
        .andExpect(content().string(containsString("運試しチャレンジ")));

    mockMvc.perform(post("/rescue").with(user(testUser.username())))
        .andExpect(status().isOk())
        .andExpect(view().name("rescue-result"))
        .andExpect(content().string(containsString("成功しました。所持金が100になりました。")))
        .andExpect(content().string(containsString("href=\"/waiting-room\"")))
        .andExpect(content().string(containsString("<span id=\"balance\">100</span>")));
  }

  @Test
  void 失敗時は利用停止と操作不可を結果画面に表示する() throws Exception {
    TestUser testUser = createUser(0, true);
    lottery.setRoll(1);

    mockMvc.perform(post("/rescue").with(user(testUser.username())))
        .andExpect(status().isOk())
        .andExpect(view().name("rescue-result"))
        .andExpect(content().string(containsString("失敗しました。")))
        .andExpect(content().string(containsString("利用停止のため、ポーカーと救済ページを操作できません。")));
  }

  @Test
  void 利用停止ユーザはGETでもPOSTでも挑戦できない() throws Exception {
    TestUser testUser = createUser(0, false);

    mockMvc.perform(get("/rescue").with(user(testUser.username())))
        .andExpect(status().isOk())
        .andExpect(view().name("rescue"))
        .andExpect(content().string(containsString("disabled=\"disabled\"")))
        .andExpect(content().string(containsString("利用停止のため、ポーカーと救済ページを操作できません。")));

    mockMvc.perform(post("/rescue").with(user(testUser.username())))
        .andExpect(status().isOk())
        .andExpect(view().name("rescue-result"))
        .andExpect(content().string(containsString("利用停止のため、ポーカーと救済ページを操作できません。")));
  }

  private TestUser createUser(int balance, boolean active) {
    String username = "rescue-view-" + UUID.randomUUID();
    assertThat(playerMapper.insert(new Player(username, balance, active))).isEqualTo(1);
    return new TestUser(username);
  }

  private record TestUser(String username) {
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