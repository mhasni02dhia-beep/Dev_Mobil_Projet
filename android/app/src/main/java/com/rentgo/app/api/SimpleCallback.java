package com.rentgo.app.api;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.HttpException;
import retrofit2.Response;

public class SimpleCallback<T> implements Callback<T> {
    public interface Success<T> {
        void onSuccess(T data);
    }

    public interface Failure {
        void onFailure(String message);
    }

    private final Success<T> success;
    private final Failure failure;

    public SimpleCallback(Success<T> success, Failure failure) {
        this.success = success;
        this.failure = failure;
    }

    @Override
    public void onResponse(Call<T> call, Response<T> response) {
        if (response.isSuccessful()) {
            success.onSuccess(response.body());
        } else {
            failure.onFailure(ApiClient.errorMessage(new HttpException(response)));
        }
    }

    @Override
    public void onFailure(Call<T> call, Throwable throwable) {
        failure.onFailure(ApiClient.errorMessage(throwable));
    }
}
