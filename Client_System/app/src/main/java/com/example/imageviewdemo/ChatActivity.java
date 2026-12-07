package com.example.imageviewdemo;

import android.os.AsyncTask;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ScrollView;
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

public class ChatActivity extends AppCompatActivity {
    TextView textChat;
    EditText editQuestion;
    Button btnSend;
    ScrollView scrollChat;
    StringBuilder chat = new StringBuilder(); // 지금까지 주고받은 내용 (화면을 닫으면 사라짐)
    PostChat taskChat;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_chat);
        textChat = (TextView)findViewById(R.id.textChat);
        editQuestion = (EditText)findViewById(R.id.editQuestion);
        btnSend = (Button)findViewById(R.id.btn_send);
        scrollChat = (ScrollView)findViewById(R.id.scrollChat);
        TextView textUser = (TextView)findViewById(R.id.textUser);
        textUser.setText("로그인 : " + getSharedPreferences("login", MODE_PRIVATE).getString("username", "")); // 로그인한 아이디
    }

    public void onClickSend(View v) {
        String question = editQuestion.getText().toString().trim();
        if (question.isEmpty()) {
            return;
        }
        chat.append("나: ").append(question).append("\n\n");
        textChat.setText(chat + "챗봇: 답 만드는 중...");
        scrollDown();
        editQuestion.setText("");
        btnSend.setEnabled(false); // 답이 올 때까지 막음
        taskChat = new PostChat();
        taskChat.execute(question);
    }

    void scrollDown() {
        scrollChat.post(() -> scrollChat.fullScroll(View.FOCUS_DOWN));
    }

    String readAll(InputStream is) throws IOException {
        BufferedReader reader = new BufferedReader(new InputStreamReader(is));
        StringBuilder result = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) {
            result.append(line);
        }
        is.close();
        return result.toString();
    }

    // 질문을 보내고 답을 받음 (/api_root/chat/)
    private class PostChat extends AsyncTask<String, Void, String> {
        String error = null;

        @Override
        protected String doInBackground(String... params) {
            try {
                String token = getSharedPreferences("login", MODE_PRIVATE).getString("token", "");
                String body = "question=" + URLEncoder.encode(params[0], "UTF-8");
                URL urlAPI = new URL(MainActivity.site_url + "/api_root/chat/");
                HttpURLConnection conn = (HttpURLConnection) urlAPI.openConnection();
                conn.setRequestProperty("Authorization", "Token " + token);
                conn.setRequestMethod("POST");
                conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
                conn.setConnectTimeout(3000);
                conn.setReadTimeout(60000); // GPT가 답을 만드는 시간
                conn.setDoOutput(true);
                OutputStream os = conn.getOutputStream();
                os.write(body.getBytes("UTF-8"));
                os.close();

                int responseCode = conn.getResponseCode();
                if (responseCode == HttpURLConnection.HTTP_OK) {
                    return new JSONObject(readAll(conn.getInputStream())).getString("answer");
                } else if (conn.getErrorStream() != null) {
                    error = new JSONObject(readAll(conn.getErrorStream())).getString("error");
                }
            } catch (IOException | JSONException e) {
                e.printStackTrace();
            }
            return null;
        }

        @Override
        protected void onPostExecute(String answer) {
            if (answer != null) {
                chat.append("챗봇: ").append(answer).append("\n\n");
            } else if (error != null) {
                chat.append("챗봇: ").append(error).append("\n\n");
            } else {
                chat.append("챗봇: 서버에 연결할 수 없습니다.\n\n");
            }
            textChat.setText(chat);
            scrollDown();
            btnSend.setEnabled(true);
        }
    }
}
