package uno.advance_team07.game;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class WaitingRoomViewTest {

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private Game game;

  @BeforeEach
  void resetGame() {
    game.reset();
  }

  @Test
  void newParticipantAppearsInWaitingRoomList() throws Exception {
    TestUser user = createUser();
    mockMvc.perform(post("/waiting-room/join").session(user.session()));

    mockMvc.perform(get("/waiting-room").session(user.session()))
        .andExpect(status().isOk())
        .andExpect(view().name("waiting-room"))
        .andExpect(content().string(containsString("参加人数")))
        .andExpect(content().string(containsString(user.username())))
        .andExpect(content().string(containsString("disabled")));
  }

  @Test
  void threeParticipantsEnableStartButtonCount() throws Exception {
    List<TestUser> users = joinUsers(3);

    mockMvc.perform(get("/waiting-room").session(users.get(0).session()))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("参加人数: <span id=\"participant-count\">3</span>")))
        .andExpect(content().string(containsString("id=\"start-game-button\"")));
  }

  @Test
  void waitingRoomViewConnectsToSseEndpoint() throws Exception {
    TestUser user = createUser();

    mockMvc.perform(get("/waiting-room/events").session(user.session()))
        .andExpect(status().isOk());
  }

  @Test
  void waitingRoomShowsLogoutLink() throws Exception {
    TestUser user = createUser();

    mockMvc.perform(get("/waiting-room").session(user.session()))
        .andExpect(status().isOk())
        .andExpect(view().name("waiting-room"))
        .andExpect(content().string(containsString("action=\"/logout\"")))
        .andExpect(content().string(containsString("ログアウト")));
  }

  private List<TestUser> joinUsers(int count) throws Exception {
    List<TestUser> users = new ArrayList<>();
    for (int i = 0; i < count; i++) {
      TestUser user = createUser();
      mockMvc.perform(post("/waiting-room/join").session(user.session()));
      users.add(user);
    }
    return users;
  }

  private TestUser createUser() throws Exception {
    String username = "waiting-view-user-" + UUID.randomUUID();
    mockMvc.perform(post("/register")
        .param("username", username)
        .param("password", "password"));

    MvcResult loginResult = mockMvc.perform(post("/login")
        .param("username", username)
        .param("password", "password"))
        .andReturn();
    MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession(false);
    assertNotNull(session);
    assertThat(username).isNotBlank();
    return new TestUser(username, session);
  }

  private record TestUser(String username, MockHttpSession session) {
  }
}
