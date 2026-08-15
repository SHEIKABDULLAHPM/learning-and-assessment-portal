# linux-assessment-systemd:latest
# Ubuntu + systemd + sudo-enabled student environment used for Linux assessments.
# The backend starts one isolated container per (student, assessment) from this
# image, executes the student's terminal commands inside it, and removes it
# after the assessment.
#
# Run requirements (baked into the backend's LinuxEnvironmentService):
#   --privileged --cgroupns=host -v /sys/fs/cgroup:/sys/fs/cgroup:rw
#   -v /run/dbus/system_bus_socket:/run/dbus/system_bus_socket:ro (optional)

FROM ubuntu:22.04

ENV container=docker
ENV DEBIAN_FRONTEND=noninteractive
ENV LANG=C.UTF-8

# systemd as PID 1 + sudo + common assessment tooling
RUN apt-get update && apt-get install -y --no-install-recommends \
        systemd \
        systemd-sysv \
        sudo \
        libpam-systemd \
        dbus \
        bash-completion \
        ca-certificates \
        curl \
        wget \
        vim-tiny \
        nano \
        less \
        git \
        python3 \
        python3-pip \
        iproute2 \
        iputils-ping \
        net-tools \
        dnsutils \
        procps \
        psmisc \
        file \
        tar \
        gzip \
        zip \
        unzip \
        tree \
        man-db \
    && rm -rf /var/lib/apt/lists/* \
    && apt-get clean

# Sudo-enabled student user. Passwordless sudo so the student can install
# packages / run admin commands inside their isolated sandbox during the exam.
RUN useradd -m -s /bin/bash student \
    && echo "student ALL=(ALL) NOPASSWD: ALL" >> /etc/sudoers.d/student \
    && chmod 440 /etc/sudoers.d/student \
    && mkdir -p /home/student/work \
    && chown -R student:student /home/student/work

# Scenario seed data for the bundled Linux Level 1 marked sheet
# (backend/src/main/resources/linux/l1sa_marked.sh + Linux_Level_1_SetA.csv).
# These are the pre-existing "inputs" the student's tasks operate on; every
# other checked path is a file the student is asked to create/output.
RUN mkdir -p /home/student/config /home/student/backup /home/student/messy \
        /home/student/permissions /home/student/search /home/student/logs \
    && printf '%s\n' \
        '# /etc/nginx/nginx.conf - LAP Linux lab reference config' \
        '' \
        'user www-data;' \
        'worker_processes auto;' \
        'error_log /var/log/nginx/error.log warn;' \
        'pid /run/nginx.pid;' \
        '' \
        'events {' \
        '    worker_connections 1024;' \
        '}' \
        '' \
        'http {' \
        '    include /etc/nginx/mime.types;' \
        '    sendfile on;' \
        '    keepalive_timeout 65;' \
        '    server {' \
        '        listen 80 default_server;' \
        '        server_name _;' \
        '        root /var/www/html;' \
        '    }' \
        '}' \
        > /home/student/config/system.conf \
    && printf '%s\n' \
        'backup-snapshot-notes.log: do not edit - taken 2026-08-14' \
        'cache.bin: seeded build artifact' \
        > /home/student/messy/notes.log \
    && printf '%s\n' \
        'temp cache junk' \
        > /home/student/messy/cache.bin \
    && printf '%s\n' \
        '[2026-08-14 08:11:02] ERROR database.connection: connection pool exhausted' \
        '[2026-08-14 08:12:47] ERROR database.connection: failed to acquire connection from pool' \
        '[2026-08-14 08:13:10] WARN  scheduler.task: retry attempt 1 for job queue' \
        '[2026-08-14 08:14:55] ERROR api.gateway: upstream timeout after 30000ms' \
        '[2026-08-14 08:16:21] ERROR database.connection: connection pool exhausted' \
        '[2026-08-14 08:17:38] WARN  scheduler.task: retry attempt 2 for job queue' \
        '[2026-08-14 08:19:02] ERROR auth.service: session token expired for user 4412' \
        '[2026-08-14 08:20:44] ERROR api.gateway: upstream connection reset by peer' \
        '[2026-08-14 08:22:13] WARN  scheduler.task: retry attempt 3 for job queue' \
        '[2026-08-14 08:23:57] ERROR database.connection: connection pool exhausted' \
        '[2026-08-14 08:25:30] ERROR auth.service: invalid refresh token presented' \
        '[2026-08-14 08:27:09] ERROR api.gateway: upstream timeout after 30000ms' \
        > /home/student/logs/error.log \
    && chown -R student:student /home/student \
    && chmod 644 /home/student/config/system.conf /home/student/logs/error.log

# Basic bash prompt for the assessment shell
RUN echo 'PS1="\\[\\033[01;32m\\]student@lap:\\[\\033[01;34m\\]\\w\\[\\033[00m\\] \\$ "' >> /home/student/.bashrc \
    && echo "alias ll='ls -la'" >> /home/student/.bashrc \
    && chown student:student /home/student/.bashrc

# systemd containers must be stopped with SIGRTMIN+3 and started with /sbin/init
STOPSIGNAL SIGRTMIN+3

CMD ["/sbin/init"]
