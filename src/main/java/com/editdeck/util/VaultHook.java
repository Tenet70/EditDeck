package com.editdeck.util;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.plugin.RegisteredServiceProvider;

/**
 * Optional Vault economy integration for estimating selection material costs.
 */
public class VaultHook {

    private Economy economy;

    public VaultHook() {
        setup();
    }

    public boolean setup() {
        if (Bukkit.getPluginManager().getPlugin("Vault") == null) {
            economy = null;
            return false;
        }
        RegisteredServiceProvider<Economy> rsp = Bukkit.getServicesManager().getRegistration(Economy.class);
        if (rsp == null) {
            economy = null;
            return false;
        }
        economy = rsp.getProvider();
        return economy != null;
    }

    public boolean isAvailable() {
        return economy != null;
    }

    public Economy getEconomy() {
        return economy;
    }

    public String formatCurrency(double amount, String symbol) {
        if (economy != null) {
            try {
                return economy.format(amount);
            } catch (Exception ignored) {
                // Fall back to configured symbol formatting
            }
        }
        return String.format("%s%,.2f", symbol, amount);
    }
}
