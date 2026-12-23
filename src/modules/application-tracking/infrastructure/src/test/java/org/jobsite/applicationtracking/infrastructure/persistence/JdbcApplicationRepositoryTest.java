package org.jobsite.applicationtracking.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;

class JdbcApplicationRepositoryTest {

  @Test
  void aUniqueViolationIsRecognisedBySqlStateInTheCauseChain() {
    SQLException sql = new SQLException("any text at all", "23505");
    assertThat(JdbcApplicationRepository.isUniqueViolation(new DuplicateKeyException("x", sql)))
        .isTrue();
    assertThat(JdbcApplicationRepository.isUniqueViolation(sql)).isTrue();
  }

  @Test
  void otherFailuresAreNot() {
    assertThat(
            JdbcApplicationRepository.isUniqueViolation(
                new RuntimeException("uq_application_seeker_job", new SQLException("x", "23503"))))
        .isFalse();
    assertThat(JdbcApplicationRepository.isUniqueViolation(new RuntimeException("x"))).isFalse();
  }
}
