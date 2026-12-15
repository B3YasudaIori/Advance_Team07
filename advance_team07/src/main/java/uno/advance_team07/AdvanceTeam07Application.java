package uno.advance_team07;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.context.annotation.Bean;

import uno.advance_team07.rescue.RescueRule;

@SpringBootApplication
@EnableAsync
public class AdvanceTeam07Application {

  @Bean
  RescueRule.Lottery rescueLottery() {
    return RescueRule.defaultLottery();
  }

  public static void main(String[] args) {
    SpringApplication.run(AdvanceTeam07Application.class, args);
  }

}
