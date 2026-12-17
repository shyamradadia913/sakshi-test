FROM postgres:18
COPY init.sql /docker-entrypoint-initdb.d/
USER postgres
HEALTHCHECK --interval=5s --retries=20 CMD pg_isready -h 127.0.0.1 -U "$POSTGRES_USER" -d "$POSTGRES_DB"
