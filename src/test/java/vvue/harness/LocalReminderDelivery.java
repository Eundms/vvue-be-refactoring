package vvue.harness;

import com.exciting.vvue.common.config.JpaAuditingConfig;
import com.exciting.vvue.notification.config.ScheduledNotification;
import com.exciting.vvue.notification.repository.VvueNotificationRepositoryImpl;
import com.exciting.vvue.notification.repository.jpa.VvueNotificationJpaRepository;
import com.exciting.vvue.notification.service.NotificationServiceImpl;
import com.exciting.vvue.schedule.model.Schedule;
import com.exciting.vvue.schedule.repository.ScheduleRepositoryImpl;
import com.exciting.vvue.schedule.repository.jpa.ScheduleJpaRepository;
import com.exciting.vvue.schedule.service.ScheduleServiceImpl;
import com.exciting.vvue.schedule.service.ScheduleTime;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Import(JpaAuditingConfig.class)
@EnableAutoConfiguration
@EntityScan("com.exciting.vvue")
@EnableJpaRepositories(basePackageClasses = {ScheduleJpaRepository.class, VvueNotificationJpaRepository.class})
public class LocalReminderDelivery {
  public static void main(String[] args) {
    var application = new SpringApplication(LocalReminderDelivery.class);
    application.setWebApplicationType(WebApplicationType.NONE);
    try (var context = application.run("--spring.jpa.hibernate.ddl-auto=none", "--spring.sql.init.mode=never",
        "--spring.flyway.enabled=false", "--spring.data.redis.repositories.enabled=false")) {
      long id = Long.parseLong(System.getenv("TEST_SCHEDULE_ID"));
      String title = System.getenv("TEST_TITLE");
      LocalDate occurrence = LocalDate.parse(System.getenv("TEST_OCCURRENCE"));
      ZoneId zone = ZoneId.of(ScheduleTime.ZONE);
      Clock clock = Clock.fixed(occurrence.minusDays(Integer.parseInt(System.getenv().getOrDefault("TEST_LEAD_DAYS", "1"))).atStartOfDay(zone).toInstant(), zone);
      var repository = new ScheduleRepositoryImpl(context.getBean(ScheduleJpaRepository.class));
      var schedules = new ScheduleServiceImpl(clock, repository, null, null, null) {
        @Override
        public List<Schedule> getReminderSchedules(LocalDate date) {
          return super.getReminderSchedules(date).stream()
              .filter(schedule -> schedule.getId() == id && title.equals(schedule.getScheduleName()))
              .toList();
        }
      };
      var notifications = new NotificationServiceImpl(
          new VvueNotificationRepositoryImpl(context.getBean(VvueNotificationJpaRepository.class)));
      new TransactionTemplate(context.getBean(PlatformTransactionManager.class)).executeWithoutResult(
          transaction -> new ScheduledNotification(clock, schedules, notifications).reserveDayBeforeSchedule());
    }
  }
}
