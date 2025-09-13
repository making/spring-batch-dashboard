package am.ik.spring.batch.dashboard.config;

import am.ik.spring.batch.dashboard.job.mappers.JobExecutionMapper;
import am.ik.spring.batch.dashboard.job.mappers.JobInstanceMapper;
import am.ik.spring.batch.dashboard.job.mappers.JobStatisticsMapper;
import am.ik.spring.batch.dashboard.job.mappers.StepExecutionMapper;
import am.ik.spring.batch.dashboard.job.mappers.mysql.MySqlJobExecutionMapper;
import am.ik.spring.batch.dashboard.job.mappers.mysql.MySqlJobInstanceMapper;
import am.ik.spring.batch.dashboard.job.mappers.mysql.MySqlJobStatisticsMapper;
import am.ik.spring.batch.dashboard.job.mappers.mysql.MySqlStepExecutionMapper;
import am.ik.spring.batch.dashboard.job.mappers.postgres.PostgresJobExecutionMapper;
import am.ik.spring.batch.dashboard.job.mappers.postgres.PostgresJobInstanceMapper;
import am.ik.spring.batch.dashboard.job.mappers.postgres.PostgresJobStatisticsMapper;
import am.ik.spring.batch.dashboard.job.mappers.postgres.PostgresStepExecutionMapper;
import am.ik.spring.batch.dashboard.job.mappers.sqlserver.SqlServerJobExecutionMapper;
import am.ik.spring.batch.dashboard.job.mappers.sqlserver.SqlServerJobInstanceMapper;
import am.ik.spring.batch.dashboard.job.mappers.sqlserver.SqlServerJobStatisticsMapper;
import am.ik.spring.batch.dashboard.job.mappers.sqlserver.SqlServerStepExecutionMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

@Configuration
public class DatabaseConfig {

    @Value("${database.type:POSTGRES}")
    private DatabaseType type;

    @Bean
    public JobInstanceMapper jobInstanceMapper(JdbcClient jdbcClient) {
        return switch ( type ) {
            case POSTGRES -> new PostgresJobInstanceMapper(jdbcClient);
            case MYSQL -> new MySqlJobInstanceMapper(jdbcClient);
            case SQLSERVER -> new SqlServerJobInstanceMapper(jdbcClient);
        };
    }

    @Bean
    public JobExecutionMapper jobExecutionMapper(JdbcClient jdbcClient, ObjectMapper objectMapper){
        return switch ( type ) {
            case POSTGRES -> new PostgresJobExecutionMapper(jdbcClient, objectMapper);
            case MYSQL -> new MySqlJobExecutionMapper(jdbcClient);
            case SQLSERVER -> new SqlServerJobExecutionMapper(jdbcClient);
        };
    }

    @Bean
    public StepExecutionMapper stepExecutionMapper(JdbcClient jdbcClient, ObjectMapper objectMapper){
        return switch ( type ) {
            case POSTGRES -> new PostgresStepExecutionMapper(jdbcClient);
            case MYSQL -> new MySqlStepExecutionMapper(jdbcClient);
            case SQLSERVER -> new SqlServerStepExecutionMapper(jdbcClient);
        };
    }

    @Bean
    public JobStatisticsMapper jobStatisticsMapper(JdbcClient jdbcClient, ObjectMapper objectMapper){
        return switch ( type ) {
            case POSTGRES -> new PostgresJobStatisticsMapper(jdbcClient, objectMapper);
            case MYSQL -> new MySqlJobStatisticsMapper(jdbcClient, objectMapper);
            case SQLSERVER -> new SqlServerJobStatisticsMapper(jdbcClient, objectMapper);
        };
    }
}
