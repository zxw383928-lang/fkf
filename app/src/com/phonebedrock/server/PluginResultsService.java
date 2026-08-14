package com.phonebedrock.server;

import android.app.IntentService;
import android.content.Intent;
import android.os.Bundle;

public class PluginResultsService extends IntentService {
    public PluginResultsService() { super("BedrockCommandResult"); }

    @Override protected void onHandleIntent(Intent intent) {
        if (intent == null) return;
        Bundle result = intent.getBundleExtra("result");
        String action = intent.getStringExtra("bedrock_action");
        String stdout = result == null ? "" : result.getString("stdout", "");
        String stderr = result == null ? "" : result.getString("stderr", "");
        String error = result == null ? "Termux 没有返回执行结果" : result.getString("errmsg", "");
        int exitCode = result == null ? -1 : result.getInt("exitCode", -1);
        MainActivity.deliverResult(action == null ? "" : action, stdout, stderr, error, exitCode);
    }
}
