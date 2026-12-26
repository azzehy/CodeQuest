variable "subscription_id" {
  description = "Azure subscription id. Find it with: az account show --query id -o tsv"
  type        = string
}

variable "dns_label" {
  description = "Unique name for the free public host name: <dns_label>.<location>.cloudapp.azure.com"
  type        = string

  validation {
    condition     = can(regex("^[a-z][a-z0-9-]{1,61}[a-z0-9]$", var.dns_label))
    error_message = "Use 3-63 lowercase letters, digits or hyphens, starting with a letter."
  }
}

variable "location" {
  description = "Azure region. Student subscriptions often allow only a few; pick one from the error message if this is refused."
  type        = string
  default     = "westeurope"
}

variable "name" {
  description = "Prefix for every resource name."
  type        = string
  default     = "codequest"
}

variable "vm_size" {
  description = "2 vCPU / 4 GB is the minimum that comfortably runs Java and Postgres together."
  type        = string
  default     = "Standard_B2s"
}

variable "os_disk_size_gb" {
  type    = number
  default = 32
}

variable "admin_username" {
  type    = string
  default = "azureuser"
}

variable "ssh_public_key_path" {
  description = "Public key that may log in. Create one with: ssh-keygen -t ed25519"
  type        = string
  default     = "~/.ssh/id_ed25519.pub"
}

variable "ssh_allowed_cidrs" {
  description = "Who may reach SSH. The default is everyone (key-only), which the GitHub deploy workflow needs. For manual deploys use [\"<your-ip>/32\"]."
  type        = list(string)
  default     = ["0.0.0.0/0"]
}
