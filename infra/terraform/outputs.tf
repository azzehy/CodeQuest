output "fqdn" {
  description = "Put this in .env as DOMAIN."
  value       = azurerm_public_ip.main.fqdn
}

output "public_ip" {
  value = azurerm_public_ip.main.ip_address
}

output "ssh_command" {
  value = "ssh ${var.admin_username}@${azurerm_public_ip.main.fqdn}"
}
