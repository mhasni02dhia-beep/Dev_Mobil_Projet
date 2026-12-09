package com.rentgo.app.api;

import android.content.Context;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.rentgo.app.local.LocalRentGoApi;
import com.rentgo.app.utils.Constants;
import com.rentgo.app.utils.SessionManager;

import java.io.IOException;
import java.util.Map;

import okhttp3.OkHttpClient;
import okhttp3.ResponseBody;
import okhttp3.logging.HttpLoggingInterceptor;
import retrofit2.HttpException;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

/** Retrofit + Django REST or standalone Offline SQLite, selected at runtime. */
public final class ApiClient {
    /** Product-level persistence mode; defaults to Offline SQLite for standalone phone testing. */
    public static final String PREFS_APP = "rentgo_app";
    public static final String KEY_OFFLINE_SQLITE = "offline_sqlite";

    private static Retrofit retrofit;
    private static RentGoApi api;
    private static Context appContext;
    private static final Gson GSON = new Gson();

    private ApiClient() {
    }

    public static synchronized void init(Context context) {
        if (api != null) return;
        appContext = context.getApplicationContext();
        rebuildApi();
    }

    public static synchronized boolean isLocalMode() {
        return appContext != null && appContext
                .getSharedPreferences(PREFS_APP, Context.MODE_PRIVATE)
                .getBoolean(KEY_OFFLINE_SQLITE, true);
    }

    public static synchronized void setLocalMode(Context context, boolean localMode) {
        Context applicationContext = context.getApplicationContext();
        appContext = applicationContext;
        applicationContext.getSharedPreferences(PREFS_APP, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_OFFLINE_SQLITE, localMode).apply();
        api = null;
        rebuildApi();
    }

    private static void rebuildApi() {
        if (appContext == null) throw new IllegalStateException("ApiClient.init(context) must be called first.");
        if (isLocalMode()) {
            api = new LocalRentGoApi(appContext);
            return;
        }
        if (retrofit == null) {
            SessionManager sessionManager = new SessionManager(appContext);
            HttpLoggingInterceptor logging = new HttpLoggingInterceptor();
            logging.setLevel(HttpLoggingInterceptor.Level.BASIC); // never log tokens
            OkHttpClient client = new OkHttpClient.Builder()
                    .addInterceptor(new AuthInterceptor(sessionManager))
                    .addInterceptor(logging)
                    .build();
            retrofit = new Retrofit.Builder()
                    .baseUrl(Constants.BASE_URL)
                    .client(client)
                    .addConverterFactory(GsonConverterFactory.create(GSON))
                    .build();
        }
        api = retrofit.create(RentGoApi.class);
    }

    public static synchronized RentGoApi api() {
        if (api == null) throw new IllegalStateException("ApiClient.init(context) must be called first.");
        return api;
    }

    public static String errorMessage(Throwable throwable) {
        if (throwable instanceof HttpException) {
            HttpException httpException = (HttpException) throwable;
            ResponseBody body = httpException.response().errorBody();
            if (body != null) {
                try {
                    String raw = body.string();
                    JsonElement parsed = JsonParser.parseString(raw);
                    if (parsed.isJsonObject()) {
                        JsonObject object = parsed.getAsJsonObject();
                        String direct = firstString(object, "detail", "error", "message");
                        if (direct != null) return direct;
                        for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
                            JsonElement value = entry.getValue();
                            if (value.isJsonArray()) {
                                JsonArray array = value.getAsJsonArray();
                                if (array.size() > 0) return array.get(0).getAsString();
                            } else if (value.isJsonPrimitive()) {
                                return value.getAsString();
                            }
                        }
                    }
                } catch (Exception ignored) {
                    // Fall through to generic message.
                }
            }
            switch (httpException.code()) {
                case 401: return "Session expirée. Veuillez vous reconnecter.";
                case 403: return "Accès refusé.";
                case 404: return "Ressource introuvable.";
                default: return "Erreur serveur (" + httpException.code() + ").";
            }
        }
        if (throwable instanceof IOException) {
            return "Erreur réseau. Vérifiez que le serveur Django est démarré.";
        }
        return "Une erreur est survenue. Veuillez réessayer.";
    }

    private static String firstString(JsonObject object, String... keys) {
        for (String key : keys) {
            if (object.has(key) && object.get(key).isJsonPrimitive()) {
                return object.get(key).getAsString();
            }
        }
        return null;
    }
}
