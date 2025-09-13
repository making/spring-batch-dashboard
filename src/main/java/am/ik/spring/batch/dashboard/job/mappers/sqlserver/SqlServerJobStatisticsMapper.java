package am.ik.spring.batch.dashboard.job.mappers.sqlserver;

import am.ik.spring.batch.dashboard.job.*;
import am.ik.spring.batch.dashboard.job.mappers.JobStatisticsMapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

@Repository
public class SqlServerJobStatisticsMapper implements JobStatisticsMapper {

	private final JdbcClient jdbcClient;

	private final ObjectMapper objectMapper;

	public SqlServerJobStatisticsMapper(final JdbcClient jdbcClient, final ObjectMapper objectMapper) {
		this.jdbcClient = jdbcClient;
		this.objectMapper = objectMapper;
	}

	@Override
	public JobStatistics getJobStatistics(int days) {
		return this.jdbcClient
			.sql("""
					WITH job_stats AS (
					    SELECT COUNT(DISTINCT ji.JOB_NAME) AS totalJobs
					    FROM BATCH_JOB_INSTANCE ji
					),
					status_counts AS (
					    SELECT je.STATUS as status, COUNT(*) AS count
					    FROM BATCH_JOB_EXECUTION je
					    GROUP BY je.STATUS
					),
					daily_stats AS (
					    SELECT
					        CAST(je.START_TIME AS DATE) AS date,
					        SUM(CASE WHEN je.STATUS = 'COMPLETED' THEN 1 ELSE 0 END) AS completed,
					        SUM(CASE WHEN je.STATUS = 'FAILED' THEN 1 ELSE 0 END) AS failed,
					        SUM(CASE WHEN je.STATUS = 'ABANDONED' THEN 1 ELSE 0 END) AS abandoned
					    FROM BATCH_JOB_EXECUTION je
					    WHERE je.START_TIME IS NOT NULL
					      AND je.START_TIME >= DATEADD(DAY, -%d, CAST(GETDATE() AS DATE))
					    GROUP BY CAST(je.START_TIME AS DATE)
					)
					SELECT
					    js.totalJobs,
					    (SELECT sc.status, sc.count FROM status_counts sc FOR JSON PATH) AS statusCounts,
					    (SELECT ds.date, ds.completed, ds.failed, ds.abandoned FROM daily_stats ds ORDER BY ds.date DESC FOR JSON PATH) AS dailyStats
					FROM job_stats js;
					"""
				.formatted(days))
			.query((rs, rowNum) -> {
				try {
					Map<JobStatus, Long> jobsByStatus = null;
					List<DailyJobStats> recentJobStatuses = null;

					String statusCountsJson = rs.getString("statusCounts");
					System.out.println("Raw JSON: " + statusCountsJson);

					if (statusCountsJson != null) {
						List<StatusCount> statusCounts = objectMapper.readValue(statusCountsJson,
								new TypeReference<>() {
								});
						System.out.println(statusCounts);
						if (statusCounts != null) {
							jobsByStatus = statusCounts.stream()
								.filter(sc -> sc.status() != null)
								.collect(Collectors.toMap(StatusCount::status, StatusCount::count, (a, b) -> a));
						}
					}
					System.out.println("jobsByStatus : " + jobsByStatus);

					String dailyStatsJson = rs.getString("dailyStats");
					if (dailyStatsJson != null) {
						recentJobStatuses = objectMapper.readValue(dailyStatsJson, new TypeReference<>() {
						});
					}

					return JobStatisticsBuilder.jobStatistics()
						.totalJobs(rs.getLong("totalJobs"))
						.jobsByStatus(Objects.requireNonNullElseGet(jobsByStatus, Map::of))
						.recentJobStatuses(Objects.requireNonNullElseGet(recentJobStatuses, List::of))
						.build();
				}
				catch (IOException e) {
					throw new UncheckedIOException(e);
				}
			})
			.single();
	}

	@Override
	public Optional<JobSpecificStatistics> getJobStatisticsByJobName(String jobName) {
		return this.jdbcClient
			.sql("""
					WITH job_data AS (
					    SELECT
					        je.JOB_EXECUTION_ID,
					        je.STATUS,
					        je.START_TIME,
					        je.END_TIME,
					        DATEDIFF(SECOND, je.START_TIME, je.END_TIME) AS duration_seconds
					    FROM BATCH_JOB_EXECUTION je
					    JOIN BATCH_JOB_INSTANCE ji ON je.JOB_INSTANCE_ID = ji.JOB_INSTANCE_ID
					    WHERE ji.JOB_NAME = :jobName
					),
					total_stats AS (
					    SELECT
					        COUNT(*) AS totalExecutions,
					        MAX(START_TIME) AS lastExecutionTime,
					        AVG(CAST(duration_seconds AS FLOAT)) AS averageDuration,
					        SUM(CASE WHEN STATUS = 'COMPLETED' THEN 1 ELSE 0 END) AS completedCount,
					        (SUM(CASE WHEN STATUS = 'COMPLETED' THEN 1 ELSE 0 END) * 100.0 / NULLIF(COUNT(*),0)) AS successRate
					    FROM job_data
					),
					status_stats AS (
					    SELECT STATUS as status, COUNT(*) AS count
					    FROM job_data
					    GROUP BY STATUS
					)
					SELECT
					    :jobName AS jobName,
					    ts.totalExecutions,
					    ts.lastExecutionTime,
					    ts.averageDuration,
					    ts.successRate,
					    (SELECT ss.status, ss.count FROM status_stats ss FOR JSON PATH) AS executionsByStatus
					FROM total_stats ts;
					""")
			.param("jobName", jobName)
			.query((rs, rowNum) -> {
				try {
					Map<JobStatus, Long> executionsByStatus = null;
					String executionsByStatusJson = rs.getString("executionsByStatus");
					if (executionsByStatusJson != null) {
						List<StatusCount> statusCounts = objectMapper.readValue(executionsByStatusJson,
								new TypeReference<>() {
								});
						if (statusCounts != null) {
							executionsByStatus = statusCounts.stream()
								.filter(sc -> sc.status() != null) // skip
								.collect(Collectors.toMap(StatusCount::status, StatusCount::count, (a, b) -> a));
						}
					}
					return JobSpecificStatisticsBuilder.jobSpecificStatistics()
						.jobName(rs.getString("jobName"))
						.totalExecutions(rs.getLong("totalExecutions"))
						.executionsByStatus(Objects.requireNonNullElseGet(executionsByStatus, Map::of))
						.averageDuration(rs.getDouble("averageDuration"))
						.lastExecutionTime(rs.getObject("lastExecutionTime", LocalDateTime.class))
						.successRate(rs.getDouble("successRate"))
						.build();
				}
				catch (IOException e) {
					throw new UncheckedIOException(e);
				}
			})
			.optional();
	}

	@Override
	public List<JobExecutionStats> getJobExecutionStats(int days) {
		return this.jdbcClient.sql("""
				SELECT ji.JOB_NAME AS jobName,
				       COUNT(je.JOB_EXECUTION_ID) AS executions
				FROM BATCH_JOB_INSTANCE ji
				JOIN BATCH_JOB_EXECUTION je ON ji.JOB_INSTANCE_ID = je.JOB_INSTANCE_ID
				WHERE je.START_TIME >= DATEADD(DAY, -%d, CAST(GETDATE() AS DATE))
				GROUP BY ji.JOB_NAME
				ORDER BY executions DESC, jobName;
				""".formatted(days)).query(JobExecutionStats.class).list();
	}

}
