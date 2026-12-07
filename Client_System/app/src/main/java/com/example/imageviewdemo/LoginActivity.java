package com.example.imageviewdemo;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.AsyncTask;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

public class LoginActivity extends AppCompatActivity {
    EditText editUsername;
    EditText editPassword;
    TextView textStatus;
    GetToken taskLogin;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);
        editUsername = (EditText)findViewById(R.id.editUsername);
        editPassword = (EditText)findViewById(R.id.editPassword);
        textStatus = (TextView)findViewById(R.id.textStatus);
    }

    public void onClickLogin(View v) {
        String username = editUsername.getText().toString().trim();
        String password = editPassword.getText().toString();
        if (username.isEmpty() || password.isEmpty()) {
            textStatus.setText("아이디와 비밀번호를 입력하세요.");
            return;
        }
        if (taskLogin != null && taskLogin.getStatus() == AsyncTask.Status.RUNNING) {
            return;
        }
        textStatus.setText("로그인 중...");
        taskLogin = new GetToken();
        taskLogin.execute(username, password);
    }

    public void onClickSignup(View v) {
        startActivity(new Intent(LoginActivity.this, SignupActivity.class));
    }

    // 아이디, 비밀번호를 보내고 토큰을 받음 (/api-token-auth/)
    private class GetToken extends AsyncTask<String, Void, String> {
        int responseCode = 0;

        @Override
        protected String doInBackground(String... params) {
            try {
                String body = "username=" + URLEncoder.encode(params[0], "UTF-8")
                        + "&password=" + URLEncoder.encode(params[1], "UTF-8");
                URL urlAPI = new URL(MainActivity.site_url + "/api-token-auth/");
                HttpURLConnection conn = (HttpURLConnection) urlAPI.openConnection();
                conn.setRequestMethod("POST");
                conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
                conn.setConnectTimeout(3000);
                conn.setReadTimeout(10000); // 클라우드 서버는 비밀번호 확인에 3초 넘게 걸림
                conn.setDoOutput(true);
                OutputStream os = conn.getOutputStream();
                os.write(body.getBytes("UTF-8"));
                os.close();

                responseCode = conn.getResponseCode();
                if (responseCode == HttpURLConnection.HTTP_OK) {
                    InputStream is = conn.getInputStream();
                    BufferedReader reader = new BufferedReader(new InputStreamReader(is));
                    StringBuilder result = new StringBuilder();
                    String line;
                    while ((line = reader.readLine()) != null) {
                        result.append(line);
                    }
                    is.close();

                    JSONObject json = new JSONObject(result.toString());
                    return json.getString("token");
                }
            } catch (IOException | JSONException e) {
                e.printStackTrace();
            }
            return null;
        }

        @Override
        protected void onPostExecute(String token) {
            if (token != null) {
                // 토큰을 저장하고 목록 화면으로
                SharedPreferences pref = getSharedPreferences("login", MODE_PRIVATE);
                pref.edit().putString("token", token).apply();
                pref.edit().putString("username", editUsername.getText().toString().trim()).apply(); // 메인 화면에 보여 줄 아이디
                startActivity(new Intent(LoginActivity.this, MainActivity.class));
                finish();
            } else if (responseCode == HttpURLConnection.HTTP_BAD_REQUEST) {
                textStatus.setText("아이디 또는 비밀번호가 틀렸습니다.");
            } else {
                textStatus.setText("서버에 연결할 수 없습니다.");
            }
        }
    }
}
