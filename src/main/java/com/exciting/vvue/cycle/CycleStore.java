package com.exciting.vvue.cycle;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
class CycleStore {
  private final JdbcTemplate jdbc;
  private final ObjectMapper mapper;

  CycleController.State load(long owner) {
    return jdbc.query("SELECT payload FROM private_cycle WHERE owner_id=?", (rs, i) -> {
      try {
        return mapper.readValue(rs.getString(1), CycleController.State.class);
      } catch (JsonProcessingException e) {
        throw new IllegalStateException("Invalid cycle data");
      }
    }, owner).stream().findFirst().orElse(CycleController.State.empty());
  }

  boolean save(long owner, CycleController.State state) {
    try {
      String payload = mapper.writeValueAsString(state);
      if (state.revision() == 1) {
        return jdbc.update("INSERT INTO private_cycle(owner_id,revision,payload) VALUES (?,1,?)",
            owner, payload) == 1;
      }
      return jdbc.update("UPDATE private_cycle SET payload=?, revision=revision+1 WHERE owner_id=? AND revision=?",
          payload, owner, state.revision()-1) == 1;
    } catch (DuplicateKeyException conflict) {
      return false;
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("Cannot store cycle data");
    }
  }
}
