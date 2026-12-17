package com.github.uoxx3.volleyplus.client;

import android.content.Context;

import com.android.volley.DefaultRetryPolicy;
import com.android.volley.Request;
import com.android.volley.RequestQueue;
import com.android.volley.toolbox.Volley;

import org.jetbrains.annotations.NotNull;

/**
 * Factory methods for configuring Volley requests and request queues for VolleyPlus.
 */
public class VolleyPlusFactory {

    /**
     * Creates a Volley request queue backed by {@link DynamicHurlStack}.
     *
     * @param context context used to create the queue; its application context is retained
     * @return a configured request queue
     */
    public static @NotNull RequestQueue newRequestQueue(@NotNull Context context) {
        return Volley.newRequestQueue(
            context.getApplicationContext(),
            new DynamicHurlStack()
        );
    }

    /**
     * Applies the VolleyPlus retry policy to a request.
     *
     * @param request the request to configure
     * @param <T>     the response type
     * @return the same request with the VolleyPlus retry policy applied
     */
    @SuppressWarnings("unchecked")
    public static <T> @NotNull Request<T> applyRetryPolicy(@NotNull Request<T> request) {
        return (Request<T>) request.setRetryPolicy(
            new DefaultRetryPolicy(
                DefaultRetryPolicy.DEFAULT_TIMEOUT_MS,
                0,
                DefaultRetryPolicy.DEFAULT_BACKOFF_MULT
            )
        );
    }

}
