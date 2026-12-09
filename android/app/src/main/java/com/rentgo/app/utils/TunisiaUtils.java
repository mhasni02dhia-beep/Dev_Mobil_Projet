package com.rentgo.app.utils;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import androidx.annotation.Nullable;

import com.rentgo.app.R;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Locale;

/** Central formatting for the Tunisian market: TND prices and +216 phone numbers. */
public final class TunisiaUtils {
    private TunisiaUtils() {
    }

    /** 85.00 -> "85,00 DT"; 85.500 -> "85,500 DT". */
    public static String money(@Nullable String rawAmount) {
        if (rawAmount == null || rawAmount.trim().isEmpty()) return "0,00 DT";
        try {
            BigDecimal amount = new BigDecimal(rawAmount.trim());
            NumberFormat format = NumberFormat.getNumberInstance(Locale.FRANCE);
            format.setMinimumFractionDigits(2);
            format.setMaximumFractionDigits(3);
            return format.format(amount) + " DT";
        } catch (NumberFormatException e) {
            return rawAmount + " DT";
        }
    }

    /** Normalise any Tunisian input to "+216XXXXXXXX". */
    public static String normalizePhone(@Nullable String raw) {
        if (raw == null) return "";
        String digits = raw.replaceAll("[^0-9]", "");
        if (digits.startsWith("216")) {
            digits = digits.substring(3);
        }
        if (digits.length() != 8) return raw.trim();
        return "+216" + digits;
    }

    /** "+21621111111" -> "+216 21 111 111". */
    public static String formatPhone(@Nullable String raw) {
        String normalized = normalizePhone(raw);
        if (!normalized.startsWith("+216") || normalized.length() != 12) return normalized;
        return "+216 " + normalized.substring(4, 6) + " "
                + normalized.substring(6, 9) + " " + normalized.substring(9);
    }

    public static boolean isValidPhone(@Nullable String raw) {
        return normalizePhone(raw).matches("\\+216[2-9]\\d{7}");
    }

    public static boolean callAgency(Context context, @Nullable String phone) {
        String normalized = normalizePhone(phone);
        if (!isValidPhone(normalized)) {
            Toast.makeText(context, R.string.agency_contact_missing, Toast.LENGTH_SHORT).show();
            return false;
        }
        Intent intent = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + normalized));
        context.startActivity(intent);
        return true;
    }

    public static boolean openWhatsApp(Context context, @Nullable String phone) {
        String normalized = normalizePhone(phone);
        if (!isValidPhone(normalized)) {
            Toast.makeText(context, R.string.agency_contact_missing, Toast.LENGTH_SHORT).show();
            return false;
        }
        String number = normalized.substring(1); // wa.me expects digits only
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + number));
        context.startActivity(intent);
        return true;
    }
}
