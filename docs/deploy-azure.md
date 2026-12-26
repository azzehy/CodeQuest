# Deploying CodeQuest to one Azure VM

One Linux VM runs the whole stack with `docker-compose.prod.yml`: Caddy (HTTPS, ports 80/443) in front of the
backend, the frontend and Postgres. Only Caddy is reachable from the internet. Written for the Azure for
Students plan ($100 credit, no domain needed: the VM gets a free `*.cloudapp.azure.com` name).

Everything below is run by you. Creating the VM spends credit, so nothing here is automatic.

## 0. Before you spend anything

1. In the Azure portal open **Cost Management > Budgets** and add a budget of $20/month with an e-mail alert.
2. Install the Azure CLI and sign in:

```powershell
winget install Microsoft.AzureCLI
az login
```

## 1. Create the VM

### Option A: Terraform (recommended)

`infra/terraform` creates everything below as code: resource group, network, firewall (22, 80, 443), a static public
IP with a free DNS name, and the VM with Docker installed on first boot. Install Terraform and the Azure CLI, then:

```powershell
winget install Hashicorp.Terraform
az login
az account show --query id -o tsv          # your subscription id
ssh-keygen -t ed25519                      # only if you have no ~/.ssh/id_ed25519.pub yet
cd infra/terraform
copy terraform.tfvars.example terraform.tfvars   # fill in subscription_id and a unique dns_label
terraform init
terraform plan
terraform apply
```

Read the `plan` before you apply: it lists exactly what will be created and costs money. When it finishes it prints
`fqdn` (your `DOMAIN`) and `ssh_command`. Docker is installed by the first boot, which takes a minute or two after
apply; `docker --version` over SSH tells you when it is ready, so you can **skip step 2**.

The state file `terraform.tfstate` stays on your PC (git ignores it). Keep it: Terraform needs it to change or delete
the infrastructure later. To remove everything, including the database: `terraform destroy`.

### Option B: Azure CLI by hand

Pick a region near your players. Student subscriptions often allow only a few regions; if a command says a
region or size is not allowed, choose another from the error message.

```powershell
$RG = "codequest-rg"; $LOC = "westeurope"; $NAME = "codequest-yourname"   # NAME must be unique in the region
az group create -n $RG -l $LOC
az vm list-skus -l $LOC --size Standard_B2 --query "[?restrictions==``[]``].name" -o tsv
```

The last line lists sizes you can use. `Standard_B2s` (2 vCPU, 4 GB) is the target: Java plus Postgres need about
2 GB, and 1 GB sizes are too small.

```powershell
az vm create -g $RG -n codequest-vm --image Ubuntu2404 --size Standard_B2s `
  --admin-username azureuser --generate-ssh-keys --os-disk-size-gb 32 `
  --public-ip-sku Standard --public-ip-address-dns-name $NAME
az vm open-port -g $RG -n codequest-vm --port 80 --priority 1010
az vm open-port -g $RG -n codequest-vm --port 443 --priority 1020
```

The output shows `fqdn`: `<NAME>.<region>.cloudapp.azure.com`. That is your `DOMAIN`. SSH logins use your key
only (password login is off). Leave port 22 open if you want the GitHub deploy workflow to work, since GitHub's
runners have changing addresses.

## 2. Install Docker on the VM (Option B only)

```powershell
ssh azureuser@<fqdn>
```

Then, on the VM:

```bash
sudo apt-get update && sudo apt-get install -y docker.io docker-compose-v2
sudo usermod -aG docker $USER && exit
```

Log in again so the group applies.

## 3. Get the code onto the VM

A read-only deploy key lets the VM pull a private repo. On the VM:

```bash
ssh-keygen -t ed25519 -f ~/.ssh/github_deploy -N ""
cat ~/.ssh/github_deploy.pub
```

Add that public key in GitHub: **repo > Settings > Deploy keys** (leave "write access" off). Then:

```bash
sudo mkdir /opt/codequest && sudo chown $USER /opt/codequest
GIT_SSH_COMMAND="ssh -i ~/.ssh/github_deploy -o StrictHostKeyChecking=accept-new" \
  git clone git@github.com:<your-github-user>/codequest.git /opt/codequest
cd /opt/codequest && git config core.sshCommand "ssh -i ~/.ssh/github_deploy"
```

## 4. Configure and start

```bash
cd /opt/codequest
cp .env.prod.example .env
nano .env          # fill in every value; generate secrets with: openssl rand -base64 48
docker compose -f docker-compose.prod.yml up -d --build
```

Set `DOMAIN` to the fqdn from step 1. The first build takes a few minutes. Caddy gets the HTTPS certificate on the
first request, so open `https://<fqdn>` and sign in with the admin account from `.env`.

Check it: `curl -fsS https://<fqdn>/api/ping`, and `docker compose -f docker-compose.prod.yml logs -f backend`.

## 5. Backups

```bash
chmod +x scripts/backup.sh && sudo mkdir -p /var/backups/codequest && sudo chown $USER /var/backups/codequest
./scripts/backup.sh
crontab -e   # add:  15 3 * * * cd /opt/codequest && ./scripts/backup.sh >> $HOME/codequest-backup.log 2>&1
```

Also copy `/var/backups/codequest` off the VM now and then (for example `scp`). Restore a dump with:
`gunzip -c file.sql.gz | docker compose -f docker-compose.prod.yml exec -T db psql -U codequest codequest`
(into an empty database).

## 6. Deploy from GitHub (optional)

`.github/workflows/deploy.yml` pulls and restarts the stack over SSH. It only runs when you start it from the
Actions tab. Create a separate key for it on your PC:

```powershell
ssh-keygen -t ed25519 -f deploy_ci -N '""'
type deploy_ci.pub | ssh azureuser@<fqdn> "cat >> ~/.ssh/authorized_keys"
ssh-keyscan -t ed25519 <fqdn>
```

In GitHub: **Settings > Secrets and variables > Actions**, add these repository secrets, then delete the local
`deploy_ci` files:

| Secret | Value |
|---|---|
| `DEPLOY_HOST` | the fqdn |
| `DEPLOY_USER` | `azureuser` |
| `DEPLOY_SSH_KEY` | contents of the private file `deploy_ci` |
| `DEPLOY_HOST_KEY` | the line printed by `ssh-keyscan` |
| `DEPLOY_URL` | `https://<fqdn>` |

The workflow uses an environment named `production`; you can add a required reviewer to it in GitHub settings.

## 7. Money and safety

- A B2s VM with disk and IP costs about $35-40 a month, so $100 lasts roughly 2.5-3 months. Check **Cost Management**
  weekly. Stop paying for compute while idle with `az vm deallocate -g codequest-rg -n codequest-vm` (the disk and IP
  still cost a little) and restart it with `az vm start`.
- To remove everything: `terraform destroy` (or `az group delete -n codequest-rg` for Option B). This deletes the database too.
- Rate limits are in memory, so run exactly one backend container.
- Update the server now and then: `sudo apt-get update && sudo apt-get upgrade -y`.
