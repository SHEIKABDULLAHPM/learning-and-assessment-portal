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

# Basic bash prompt for the assessment shell
RUN echo 'PS1="\\[\\033[01;32m\\]student@lap:\\[\\033[01;34m\\]\\w\\[\\033[00m\\] \\$ "' >> /home/student/.bashrc \
    && echo "alias ll='ls -la'" >> /home/student/.bashrc \
    && chown student:student /home/student/.bashrc

# systemd containers must be stopped with SIGRTMIN+3 and started with /sbin/init
STOPSIGNAL SIGRTMIN+3

CMD ["/sbin/init"]
