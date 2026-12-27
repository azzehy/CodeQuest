# Every command we ran after `terraform apply`, explained word by word

Two different terminals were involved. Each command below says which one:

- **PC / PowerShell**: your Windows computer, in the project folder.
- **VM / bash**: the Linux server in Azure, after you connected with `ssh`. (`$` in examples is the prompt, not typed.)

General words used everywhere:

| Word | Meaning |
|---|---|
| **flag / option** | Something starting with `-` or `--` that changes how a command behaves. `-f` is short form, `--build` is long form. |
| **argument** | A value given to a command, such as a file name. |
| **`~`** | Your home folder (`/home/azureuser` on the VM). |
| **`&&`** | "Run the next command only if the previous one succeeded." |
| **`\|` (pipe)** | Sends the output of the left command into the right command as its input. |
| **`>` / `>>`** | Writes output into a file, replacing it (`>`) or adding to the end (`>>`). |
| **`2>&1`** | Sends error messages (stream 2) to the same place as normal output (stream 1). |
| **`/dev/null`** | A black hole: anything written there disappears. |
| **`$VAR`, `$(...)`** | `$VAR` is replaced by a variable's value. `$(command)` is replaced by what the command prints. |
| **`sudo`** | Run this one command with administrator rights. |

---

## Part 1: On your PC (PowerShell)

### 1. `cd infra\terraform`
- `cd` = change directory (move into a folder).
- `infra\terraform` = the folder inside the project that holds the Terraform files. `\` separates folders on Windows.
- Terraform only reads `.tf` files in the folder you run it from, which is why running it from the wrong folder said "empty directory".

### 2. `terraform apply`
- `terraform` = the program that builds infrastructure from code.
- `apply` = compare what the code describes with what exists in Azure, show the difference as a plan, then make it real after you type `yes`. It created the resource group, network, firewall, public IP and the VM.
- While it ran, Azure also started the VM, which ran the first-boot script (see section "cloud-init.yaml" below).

### 3. `terraform output`
- `output` = print the values declared in `outputs.tf`: `fqdn` (the site name), `public_ip`, and `ssh_command`.

### 4. `ssh azureuser@codequest-azzehizi.denmarkeast.cloudapp.azure.com`
- `ssh` = "secure shell", a program that opens a remote terminal on another machine over an encrypted connection.
- `azureuser` = the Linux user created on the VM (the `admin_username` in Terraform).
- `@` = separates the user from the machine.
- `codequest-azzehizi.denmarkeast.cloudapp.azure.com` = the VM's public DNS name (from `terraform output`).
- It logs in with your private key (`~/.ssh/id_ed25519`). The matching public key was installed on the VM by Terraform, and password login is disabled.
- The first time it asks whether to trust the server's fingerprint. `yes` stores it in `~/.ssh/known_hosts`. If the fingerprint ever changes, ssh warns you.

### 5. `scp azureuser@codequest-azzehizi.denmarkeast.cloudapp.azure.com:/var/backups/codequest/*.sql.gz .`
- `scp` = secure copy: copies files over ssh.
- `azureuser@host:/path` = the source, a file on the VM.
- `/var/backups/codequest/` = the backup folder; `*.sql.gz` = every file whose name ends in `.sql.gz` (`*` matches anything).
- `.` = the destination: the current folder on your PC.

---

## Part 2: On the VM (bash)

### 6. `cloud-init status --wait`
- `cloud-init` = the tool Ubuntu uses to run set-up instructions on first boot.
- `status` = report whether it finished. `--wait` = do not return until it has finished.
- You want `status: done`.

### 7. `docker --version` and `docker compose version`
- `docker` = the container program. `--version` prints its version, proving it was installed.
- `docker compose` = the add-on that runs several containers from one file. Note: `version` here is a word (subcommand), not a flag.

### 8. `ssh-keygen -t ed25519 -f ~/.ssh/github_deploy -N ""`
- `ssh-keygen` = creates an SSH key pair (a private key you keep secret and a public key you share).
- `-t ed25519` = key type: a modern, short, strong algorithm.
- `-f ~/.ssh/github_deploy` = file name to write. It creates two files: `github_deploy` (private) and `github_deploy.pub` (public).
- `-N ""` = passphrase is empty. This lets the server use the key without anyone typing a password. The trade-off: anyone who copies the private file can use it, which is why it is read-only on GitHub and stays on the VM.

### 9. `cat ~/.ssh/github_deploy.pub`
- `cat` = print a file. The `.pub` file is the public half, safe to paste into GitHub's "Deploy keys".

### 10. `GIT_SSH_COMMAND="ssh -i ~/.ssh/github_deploy -o StrictHostKeyChecking=accept-new" git clone git@github.com:<user>/codequest.git /opt/codequest`
- `GIT_SSH_COMMAND="..."` placed before a command sets an environment variable for that one command only. Git uses it as the ssh command.
- `ssh -i ~/.ssh/github_deploy` = `-i` (identity) says "log in using this private key".
- `-o StrictHostKeyChecking=accept-new` = `-o` sets a config option. `accept-new` automatically trusts GitHub's fingerprint the first time but refuses if it later changes.
- `git clone` = download a copy of a repository.
- `git@github.com:<user>/codequest.git` = the repository's SSH address (user `git` on `github.com`, then owner and repo).
- `/opt/codequest` = where to put it. `/opt` is the standard Linux folder for add-on software; Terraform's first-boot script made the folder and gave `azureuser` ownership.

### 11. `cd /opt/codequest && git config core.sshCommand "ssh -i ~/.ssh/github_deploy"`
- `cd /opt/codequest` = move into the project.
- `&&` = continue only if that worked.
- `git config core.sshCommand "..."` = saves a setting in this repository, so every future `git pull` here uses the deploy key without the `GIT_SSH_COMMAND` prefix.

### 12. `git log --oneline -3`
- `git log` = show the history of commits.
- `--oneline` = one short line per commit. `-3` = only the latest three. Used to confirm the VM got your latest merge.

### 13. Creating the `.env` file
```bash
read -p "Admin username: " AU
read -p "Admin email: " AE
read -s -p "Admin password (12+ chars, avoid \$ # quotes and spaces): " AP; echo
cat > .env <<EOF
DOMAIN=codequest-azzehizi.denmarkeast.cloudapp.azure.com
DB_NAME=codequest
DB_USER=codequest
DB_PASSWORD=$(openssl rand -base64 24 | tr -d '=+/\n')
JWT_SECRET=$(openssl rand -base64 48 | tr -d '\n')
ADMIN_USERNAME=$AU
ADMIN_EMAIL=$AE
ADMIN_PASSWORD=$AP
ALLOW_SELF_REVIEW=false
EOF
chmod 600 .env
unset AU AE AP
```
- `read` = wait for you to type and store it in a variable. `-p "text"` shows a prompt. `-s` = silent, so the password is not shown. `AU`, `AE`, `AP` = the variable names (admin user, email, password).
- `; echo` = after the hidden password, print a blank line so the next output starts on a new line.
- `\$` inside the prompt text = a literal dollar sign instead of a variable.
- `cat > .env <<EOF ... EOF` = a "here-document": everything between `<<EOF` and the closing `EOF` is fed to `cat`, and `> .env` writes it into the file `.env`. `EOF` is just an agreed end marker.
- `$(openssl rand -base64 24 | tr -d '=+/\n')` = run `openssl rand -base64 24` (24 cryptographically random bytes written as text), then `tr -d '=+/\n'` (`tr` = translate; `-d` = delete) removes the characters `=`, `+`, `/` and newline, which can break file formats. The result becomes the database password.
- `openssl rand -base64 48 | tr -d '\n'` = the same idea with 48 bytes, keeping only the newline removal. It signs login tokens.
- `$AU`, `$AE`, `$AP` = replaced with what you typed.
- `ALLOW_SELF_REVIEW=false` = an author cannot approve their own challenge.
- `chmod 600 .env` = `chmod` changes permissions; `600` means owner can read and write, nobody else can do anything.
- `unset AU AE AP` = forget those variables, so the password does not linger in the shell session.

### 14. `ls -l .env`
- `ls` = list files; `-l` = long format, showing permissions and size. Expect `-rw-------`.

### 15. `docker compose -f docker-compose.prod.yml up -d --build`
- `-f docker-compose.prod.yml` = `-f` (file): use the production definition, not the default `docker-compose.yml`.
- `up` = create and start the services (`db`, `backend`, `frontend`, `caddy`).
- `-d` = detached: run in the background and give the terminal back.
- `--build` = build the images from the source folders first. The backend (Java) and frontend (Angular) compile here, which is why it takes minutes.

### 16. `docker compose -f docker-compose.prod.yml ps`
- `ps` = process status: lists each service and whether it is running or restarting.

### 17. `curl -fsS https://codequest-azzehizi.denmarkeast.cloudapp.azure.com/api/ping`
- `curl` = fetch a web address from the command line.
- `-f` = fail: exit with an error on HTTP errors (like 404 or 502) rather than printing the error page.
- `-s` = silent: hide the progress meter. `-S` = but still show an error message if it fails. They are written together as `-fsS`.
- The address ends in `/api/ping`, a simple endpoint that answers when the backend is alive. Fetching it over `https://` also makes Caddy obtain the certificate on first use.

### 18. `docker compose -f docker-compose.prod.yml logs --tail=40 backend | grep -E "ERROR|WARN|Started|Admin account"`
- `logs` = show what a service printed. `--tail=40` = only the last 40 lines. `backend` = which service.
- `| grep` = send those lines into `grep`, which keeps only lines matching a pattern.
- `-E` = extended pattern syntax, so `|` means "or". The quoted text keeps lines containing `ERROR`, `WARN`, `Started` or `Admin account`.

### 19. `chmod +x scripts/backup.sh && sudo mkdir -p /var/backups/codequest && sudo chown $USER /var/backups/codequest`
- `chmod +x` = make the file executable (`+x`), so it can be run as a program.
- `sudo mkdir -p /var/backups/codequest` = create the folder. `-p` means "also create parent folders, and do not complain if it already exists". It needs `sudo` because `/var` belongs to the administrator.
- `sudo chown $USER /var/backups/codequest` = `chown` changes the owner. `$USER` is your login name (`azureuser`), so the script can write there without `sudo`.

### 20. `./scripts/backup.sh`
- `./` = "in the current folder". Without it the shell searches only system folders. This runs the backup script (explained next).

### 21. `ls /var/backups/codequest/`
- Lists the backup files, proving one was written.

### 22. Scheduling: `(crontab -l 2>/dev/null; echo '15 3 * * * cd /opt/codequest && ./scripts/backup.sh >> $HOME/codequest-backup.log 2>&1') | crontab -`
- `cron` = the Linux scheduler; `crontab` = your list of scheduled jobs.
- `crontab -l` = print the current list. `2>/dev/null` hides the "no crontab" message when the list is empty.
- `echo '...'` = print one new line (the job).
- The parentheses `( ... ; ... )` group both commands so their combined output goes through the pipe.
- `| crontab -` = replace the list with what arrives on input (`-` means "read from the pipe"). This adds the job and keeps old ones.
- The job line `15 3 * * * command` has five time fields: minute `15`, hour `3`, day-of-month `*` (every), month `*`, weekday `*`. So: every day at 03:15.
- `cd /opt/codequest && ./scripts/backup.sh` = go to the project and run the backup (cron starts from your home folder, so it needs the `cd`).
- `>> $HOME/codequest-backup.log 2>&1` = append normal output and errors to a log file in your home folder.

### 23. `crontab -l`
- Print the schedule to confirm the line exists, once.

### 24. `ls -l /var/backups/codequest/ && tail -3 ~/codequest-backup.log`
- `ls -l` = list with sizes and dates. `tail -3` = show the last 3 lines of the log file.

### 25. The restore test
```bash
f=$(ls -t /var/backups/codequest/*.sql.gz | head -1)
docker compose -f docker-compose.prod.yml exec -T db psql -U codequest -d postgres -c "create database restore_test;"
gunzip -c "$f" | docker compose -f docker-compose.prod.yml exec -T db psql -q -U codequest -d restore_test > /dev/null
docker compose -f docker-compose.prod.yml exec -T db psql -U codequest -d restore_test -c "select count(*) as players from player;"
docker compose -f docker-compose.prod.yml exec -T db psql -U codequest -d postgres -c "drop database restore_test;"
```
- `f=$(ls -t ... | head -1)` = store the newest backup's path in `f`. `ls -t` sorts newest first; `head -1` keeps only the first line.
- `docker compose ... exec` = run a command inside the running `db` container. `-T` = do not attach a terminal (needed when piping data in).
- `psql` = the PostgreSQL command-line client. `-U codequest` = connect as this database user. `-d name` = which database. `-c "SQL"` = run this SQL statement and exit. `-q` = quiet.
- `create database restore_test;` = a temporary empty database, separate from the live one.
- `gunzip -c "$f"` = decompress the backup and print it (`-c` = to the screen, keeping the original file).
- `| ... psql ... -d restore_test > /dev/null` = feed the SQL into the temporary database; hide the noise.
- `select count(*) as players from player;` = count the rows in the `player` table; it should equal your registered players.
- `drop database restore_test;` = delete the temporary database again.

---

## Part 3: The scripts themselves

### `scripts/backup.sh`
```bash
#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
set -a; . ./.env; set +a
dir="${BACKUP_DIR:-/var/backups/codequest}"
mkdir -p "$dir"
file="$dir/codequest-$(date -u +%Y%m%dT%H%M%SZ).sql.gz"
docker compose -f docker-compose.prod.yml exec -T db pg_dump -U "${DB_USER:-codequest}" "${DB_NAME:-codequest}" | gzip > "$file"
test -s "$file"
find "$dir" -name 'codequest-*.sql.gz' -mtime +14 -delete
echo "$(date -u +%FT%TZ) wrote $file ($(du -h "$file" | cut -f1))"
```
- `#!/usr/bin/env bash` = first line ("shebang"): run this file with bash.
- `set -euo pipefail` = stop on trouble. `-e` exit when any command fails. `-u` treat an undefined variable as an error. `-o pipefail` a pipeline fails if any part fails (so a failed dump is not hidden by `gzip` succeeding).
- `cd "$(dirname "$0")/.."` = `$0` is the script's own path; `dirname` gives its folder (`scripts`); `/..` goes one level up to the project root. This lets the script work no matter where it is started from.
- `set -a; . ./.env; set +a` = `. ./.env` ("source") reads `.env` as variable settings; `set -a` makes every variable set meanwhile exported, so the script can use `DB_USER` and others; `set +a` switches that off.
- `dir="${BACKUP_DIR:-/var/backups/codequest}"` = use the variable `BACKUP_DIR` if set, otherwise (`:-`) the default folder.
- `mkdir -p "$dir"` = make sure the folder exists.
- `file="$dir/codequest-$(date -u +%Y%m%dT%H%M%SZ).sql.gz"` = build the file name with a timestamp. `date -u` = in UTC; `+%Y%m%dT%H%M%SZ` = year, month, day, `T`, hour, minute, second, `Z`.
- `pg_dump` = PostgreSQL's export tool; it prints the whole database as SQL text. `| gzip > "$file"` compresses it and writes it to the file.
- `test -s "$file"` = succeed only if the file exists and is not empty. With `set -e`, an empty backup stops the script with an error.
- `find "$dir" -name 'codequest-*.sql.gz' -mtime +14 -delete` = search the folder for backups matching the name whose age is over 14 days (`-mtime +14`) and delete them.
- `echo "... wrote $file ($(du -h "$file" | cut -f1))"` = print a summary line. `du -h` = size in human-readable units; `cut -f1` = keep only the first column (the size).

### `infra/terraform/cloud-init.yaml` (ran once, at first boot, before you connected)
```yaml
#cloud-config
package_update: true
packages:
  - docker.io
  - docker-compose-v2
runcmd:
  - usermod -aG docker ${admin_username}
  - mkdir -p /opt/codequest
  - chown ${admin_username}:${admin_username} /opt/codequest
  - systemctl enable --now docker
```
- `#cloud-config` = marks the file as cloud-init instructions.
- `package_update: true` = refresh the package list first (like `apt update`).
- `packages:` = install `docker.io` (Docker) and `docker-compose-v2` (the `docker compose` plugin).
- `usermod -aG docker azureuser` = `usermod` modifies a user; `-aG docker` = **a**ppend to the **G**roup `docker`, so `azureuser` can run `docker` without `sudo` (after logging in again).
- `mkdir -p /opt/codequest` = create the app folder.
- `chown user:group /opt/codequest` = make `azureuser` the owner of it.
- `systemctl enable --now docker` = `systemctl` controls background services. `enable` = start on every boot; `--now` = also start right now.
- `${admin_username}` = a Terraform placeholder, replaced by `azureuser` before the file reached the VM.
