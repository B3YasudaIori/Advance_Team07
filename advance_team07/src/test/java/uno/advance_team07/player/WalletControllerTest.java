package uno.advance_team07.player;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class WalletControllerTest {

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private PlayerMapper playerMapper;

  @Test
  void 未ログインなら所持金画面を表示せずログインへ誘導する() throws Exception {
    mockMvc.perform(get("/wallet"))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/login"));
  }

  @Test
  void ログイン中のユーザには自分の初期所持金200だけが表示される() throws Exception {
    mockMvc.perform(post("/register")
        .param("username", "wallet-user-a")
        .param("password", "password"))
        .andExpect(status().isOk());

    MvcResult loginResult = mockMvc.perform(post("/login")
        .param("username", "wallet-user-a")
        .param("password", "password"))
        .andExpect(status().isOk())
        .andReturn();

    MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession(false);
    mockMvc.perform(get("/wallet").session(session))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("wallet-user-a さんの所持金")))
        .andExpect(content().string(containsString("<span>200</span>")));
  }

  @Test
  void 一方のログイン中には他方の所持金を表示しない() throws Exception {
    mockMvc.perform(post("/register")
        .param("username", "wallet-separation-a")
        .param("password", "password"));
    mockMvc.perform(post("/register")
        .param("username", "wallet-separation-b")
        .param("password", "password"));

    playerMapper.updateBalance("wallet-separation-b", 500);

    MvcResult loginResult = mockMvc.perform(post("/login")
        .param("username", "wallet-separation-a")
        .param("password", "password"))
        .andExpect(status().isOk())
        .andReturn();

    MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession(false);
    mockMvc.perform(get("/wallet").session(session))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("wallet-separation-a さんの所持金")))
        .andExpect(content().string(containsString("<span>200</span>")))
        .andExpect(content().string(not(containsString("<span>500</span>"))))
        .andExpect(content().string(not(containsString("wallet-separation-b さんの所持金"))));
  }
}
