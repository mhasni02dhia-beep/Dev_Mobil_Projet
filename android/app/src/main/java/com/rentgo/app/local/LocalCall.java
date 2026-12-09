package com.rentgo.app.local;

import okhttp3.Request;
import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** Synchronous local replacement for retrofit2.Call; no HTTP is performed. */
public final class LocalCall<T> implements Call<T> {
    private final T body;
    private final Throwable error;
    private boolean executed;
    private boolean canceled;

    private LocalCall(T body, Throwable error) {
        this.body = body;
        this.error = error;
    }

    public static <T> LocalCall<T> success(T body) {
        return new LocalCall<>(body, null);
    }

    public static <T> LocalCall<T> failure(String message) {
        return new LocalCall<>(null, new LocalException(message));
    }

    @Override
    public void enqueue(Callback<T> callback) {
        if (canceled) return;
        executed = true;
        if (error != null) callback.onFailure(this, error);
        else callback.onResponse(this, Response.success(body));
    }

    @Override
    public boolean isExecuted() {
        return executed;
    }

    @Override
    public void cancel() {
        canceled = true;
    }

    @Override
    public boolean isCanceled() {
        return canceled;
    }

    @Override
    public Call<T> clone() {
        return new LocalCall<>(body, error);
    }

    @Override
    public Response<T> execute() {
        executed = true;
        return Response.success(body);
    }

    @Override
    public Request request() {
        return new Request.Builder().url("http://localhost/").build();
    }

    @Override
    public okio.Timeout timeout() {
        return okio.Timeout.NONE;
    }

    public static class LocalException extends RuntimeException {
        public LocalException(String message) {
            super(message);
        }
    }
}
