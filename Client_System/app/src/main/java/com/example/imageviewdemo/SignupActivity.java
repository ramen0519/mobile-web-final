package com.example.imageviewdemo;

import android.content.Intent;
import android.os.AsyncTask;
import android.os.Bundle;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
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
import java.nio.charset.StandardCharsets;

public class SignupActivity extends AppCompatActivity {
    static final String[] ALLERGIES = {"달걀", "우유", "밀", "대두", "땅콩", "호두", "메밀", "새우", "게", "고등어"};
    static final String[] COOK_METHODS = {"끓이기", "볶기", "굽기", "찌기", "튀기기", "전자레인지", "불 없이"};
    boolean[] allergyChecked = new boolean[ALLERGIES.length];
    CheckBox[] cookBoxes = new CheckBox[COOK_METHODS.length];
    EditText editUsername;
    EditText editPassword;
    EditText editPassword2;
    EditText editDislikes;
    TextView textAllergy;
    TextView textStatus;
    PostSignup taskSignup;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_signup);
        editUsername = (EditText)findViewById(R.id.editUsername);
        editPassword = (EditText)findViewById(R.id.editPassword);
        editPassword2 = (EditText)findViewById(R.id.editPassword2);
        editDislikes = (EditText)findViewById(R.id.editDislikes);
        textAllergy = (TextView)findViewById(R.id.textAllergy);
        textStatus = (TextView)findViewById(R.id.textStatus);

        // 조리방식 체크박스 (처음엔 전부 체크)
        GridLayout gridCook = (GridLayout)findViewById(R.id.gridCook);
        for (int i = 0; i < COOK_METHODS.length; i++) {
            CheckBox box = new CheckBox(this);
            box.setText(COOK_METHODS[i]);
            box.setChecked(true);
            GridLayout.LayoutParams params = new GridLayout.LayoutParams(
                    GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f));
            params.width = 0;
            gridCook.addView(box, params);
            cookBoxes[i] = box;
        }
    }

    public void onClickAllergy(View v) {
        new AlertDialog.Builder(this)
                .setTitle("알레르기 선택")
                .setMultiChoiceItems(ALLERGIES, allergyChecked, (dialog, which, isChecked) -> {
                    allergyChecked[which] = isChecked;
                    String text = join(ALLERGIES, allergyChecked, ", ");
                    textAllergy.setText(text.isEmpty() ? "없음" : text);
                })
                .setPositiveButton("확인", null)
                .show();
    }

    // 체크된 이름만 이어 붙임
    String join(String[] names, boolean[] checked, String sep) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < names.length; i++) {
            if (checked[i]) {
                if (result.length() > 0) result.append(sep);
                result.append(names[i]);
            }
        }
        return result.toString();
    }

    String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    public void onClickSubmit(View v) {
        String username = editUsername.getText().toString().trim();
        String password = editPassword.getText().toString();
        String password2 = editPassword2.getText().toString();
        boolean[] cookChecked = new boolean[COOK_METHODS.length];
        for (int i = 0; i < COOK_METHODS.length; i++) {
            cookChecked[i] = cookBoxes[i].isChecked();
        }
        String cook = join(COOK_METHODS, cookChecked, ",");

        if (username.isEmpty() || password.isEmpty()) {
            textStatus.setText("아이디와 비밀번호를 입력하세요.");
            return;
        }
        if (!password.equals(password2)) {
            textStatus.setText("비밀번호가 일치하지 않습니다.");
            return;
        }
        if (cook.isEmpty()) {
            textStatus.setText("조리방식을 하나 이상 고르세요.");
            return;
        }
        if (taskSignup != null && taskSignup.getStatus() == AsyncTask.Status.RUNNING) {
            return;
        }
        String body = "username=" + enc(username)
                + "&password1=" + enc(password)
                + "&password2=" + enc(password2)
                + "&allergies=" + enc(join(ALLERGIES, allergyChecked, ","))
                + "&dislikes=" + enc(editDislikes.getText().toString().trim())
                + "&cook_methods=" + enc(cook);
        textStatus.setText("가입 중...");
        taskSignup = new PostSignup();
        taskSignup.execute(body);
    }

    // 응답 내용을 문자열로 읽음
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

    // 가입 정보를 보내고 토큰을 받음 (/api_root/signup/)
    private class PostSignup extends AsyncTask<String, Void, String> {
        String error = null;

        @Override
        protected String doInBackground(String... params) {
            try {
                URL urlAPI = new URL(MainActivity.site_url + "/api_root/signup/");
                HttpURLConnection conn = (HttpURLConnection) urlAPI.openConnection();
                conn.setRequestMethod("POST");
                conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
                conn.setConnectTimeout(3000);
                conn.setReadTimeout(10000); // 클라우드 서버는 비밀번호 저장에 3초 넘게 걸림
                conn.setDoOutput(true);
                OutputStream os = conn.getOutputStream();
                os.write(params[0].getBytes("UTF-8"));
                os.close();

                int responseCode = conn.getResponseCode();
                if (responseCode == HttpURLConnection.HTTP_CREATED) {
                    JSONObject json = new JSONObject(readAll(conn.getInputStream()));
                    return json.getString("token");
                } else if (responseCode == HttpURLConnection.HTTP_BAD_REQUEST) {
                    // 서버가 알려준 오류 (아이디 중복, 짧은 비밀번호 등)
                    error = new JSONObject(readAll(conn.getErrorStream())).getString("error");
                }
            } catch (IOException | JSONException e) {
                e.printStackTrace();
            }
            return null;
        }

        @Override
        protected void onPostExecute(String token) {
            if (token != null) {
                // 토큰을 저장하고 바로 목록 화면으로
                getSharedPreferences("login", MODE_PRIVATE).edit().putString("token", token).apply();
                getSharedPreferences("login", MODE_PRIVATE).edit().putString("username", editUsername.getText().toString().trim()).apply(); // 메인 화면에 보여 줄 아이디
                Intent intent = new Intent(SignupActivity.this, MainActivity.class);
                intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(intent);
            } else if (error != null) {
                textStatus.setText(error);
            } else {
                textStatus.setText("서버에 연결할 수 없습니다.");
            }
        }
    }
}
