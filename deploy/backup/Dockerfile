# Nightly database backup job (Cloud Run Job, started by Cloud Scheduler at 02:00 Kampala time).
# Neon's free plan only keeps 6 hours of history, so we keep our own daily copies for 30 days.
# Use the same major version as the Neon project (Postgres 17).
FROM postgres:17-alpine
COPY backup.sh /backup.sh
RUN sed -i 's/\r$//' /backup.sh && chmod +x /backup.sh
CMD ["/backup.sh"]
