package uno.advance_team07.player;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface PlayerMapper {

  @Insert("INSERT INTO players (username, balance, active) VALUES (#{username}, #{balance}, #{active})")
  int insert(Player player);

  @Select("SELECT username, balance, active FROM players WHERE username = #{username}")
  Player findByUsername(String username);

  @Update("UPDATE players SET balance = #{balance} WHERE username = #{username}")
  int updateBalance(@Param("username") String username, @Param("balance") int balance);

  @Update("UPDATE players SET balance = #{balance}, active = #{active} "
      + "WHERE username = #{username} AND balance <= 0 AND active = TRUE")
  int updateRescueStateIfEligible(@Param("username") String username,
      @Param("balance") int balance, @Param("active") boolean active);
}
