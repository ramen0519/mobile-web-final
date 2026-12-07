package com.example.imageviewdemo;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.AsyncTask;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity {
    private static final int MY_PERMISSIONS_REQUEST_WRITE_EXTERNAL_STORAGE = 1;
    ImageView imgView;
    TextView textView;
    static String site_url = "https://ramen0519.pythonanywhere.com"; // 클라우드 서버, 로그인 화면도 같이 씀
    //static String site_url = "http://10.0.2.2:8000"; // 로컬 서버
    JSONObject post_json;
    String imageUrl = null;
    Bitmap bmImg = null;
    CloadImage taskDownload;
    //PutPost taskUpload;
    PostRecipe taskRecipe;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        //imgView = (ImageView) findViewById(R.id.imgView);
        textView = (TextView)findViewById(R.id.textView);
        TextView textUser = (TextView)findViewById(R.id.textUser);
        textUser.setText("로그인 : " + getSharedPreferences("login", MODE_PRIVATE).getString("username", "")); // 로그인한 아이디
    }

    public void onClickDownload(View v) {
        if (taskDownload != null && taskDownload.getStatus() == AsyncTask.Status.RUNNING) {
            taskDownload.cancel(true);
        }
        taskDownload = new CloadImage();
        taskDownload.execute(site_url + "/api_root/Post/mine/"); // 내 글 목록 (새 API)
        Toast.makeText(getApplicationContext(), "Download", Toast.LENGTH_LONG).show();
    }

    public void onClickRecipe(View v) {
        if (taskRecipe != null && taskRecipe.getStatus() == AsyncTask.Status.RUNNING) {
            return;
        }
        textView.setText("레시피 만드는 중...");
        taskRecipe = new PostRecipe();
        taskRecipe.execute(site_url + "/api_root/recipe/");
    }

    public void onClickChat(View v) {
        startActivity(new Intent(MainActivity.this, ChatActivity.class));
    }

    private class CloadImage extends AsyncTask<String, Integer, List<Bitmap>> {
        List<String> captionList = new ArrayList<>(); // 사진 밑 글자

        @Override
        protected List<Bitmap> doInBackground(String... urls) {
            List<Bitmap> bitmapList = new ArrayList<>();
            try {
                String apiUrl = urls[0];
                String token = getSharedPreferences("login", MODE_PRIVATE).getString("token", ""); // 로그인 때 받은 토큰
                URL urlAPI = new URL(apiUrl);
                HttpURLConnection conn = (HttpURLConnection) urlAPI.openConnection();
                conn.setRequestProperty("Authorization", "Token " + token);
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(3000);
                conn.setReadTimeout(3000);

                int responseCode = conn.getResponseCode();
                if (responseCode == HttpURLConnection.HTTP_OK) {
                    InputStream is = conn.getInputStream();
                    BufferedReader reader = new BufferedReader(new InputStreamReader(is));
                    StringBuilder result = new StringBuilder();
                    String line;
                    while ((line = reader.readLine()) != null) {
                        result.append(line);
                    }
                    is.close();

                    String strJson = result.toString();
                    JSONArray aryJson = new JSONArray(strJson);
                    // 배열 내 모든 이미지 다운로드
                    for (int i = 0; i < aryJson.length(); i++) {
                        post_json = (JSONObject) aryJson.get(i);
                        imageUrl = post_json.getString("image");
                        if (!imageUrl.equals("")) {
                            URL myImageUrl = new URL(imageUrl);
                            conn = (HttpURLConnection) myImageUrl.openConnection();
                            InputStream imgStream = conn.getInputStream();

                            Bitmap imageBitmap = BitmapFactory.decodeStream(imgStream);
                            bitmapList.add(imageBitmap); // 이미지 리스트에 추가
                            imgStream.close();
                            captionList.add(post_json.getString("title") + " (" + post_json.getString("text") + ")");
                        }
                    }
                }
            } catch (IOException | JSONException e) {
                e.printStackTrace();
            }
            return bitmapList;
        }

        @Override
        protected void onPostExecute(List<Bitmap> images) {
            if (images.isEmpty()) {
                textView.setText("불러올 이미지가 없습니다.");
            } else {
                textView.setText("이미지 로드 성공!");
                RecyclerView recyclerView = findViewById(R.id.recyclerView);
                ImageAdapter adapter = new ImageAdapter(images, captionList);
                recyclerView.setLayoutManager(new LinearLayoutManager(MainActivity.this));
                recyclerView.setAdapter(adapter);
            }
        }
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

    // 오늘 사진으로 레시피를 받음 (/api_root/recipe/)
    private class PostRecipe extends AsyncTask<String, Void, String> {
        String error = null;

        @Override
        protected String doInBackground(String... urls) {
            try {
                String token = getSharedPreferences("login", MODE_PRIVATE).getString("token", "");
                URL urlAPI = new URL(urls[0]);
                HttpURLConnection conn = (HttpURLConnection) urlAPI.openConnection();
                conn.setRequestProperty("Authorization", "Token " + token);
                conn.setRequestMethod("POST");
                conn.setConnectTimeout(3000);
                conn.setReadTimeout(60000); // GPT가 생각하는 시간
                conn.setDoOutput(true);
                OutputStream os = conn.getOutputStream(); // 보낼 내용 없음
                os.close();

                int responseCode = conn.getResponseCode();
                if (responseCode == HttpURLConnection.HTTP_OK) {
                    return readAll(conn.getInputStream());
                } else if (conn.getErrorStream() != null) {
                    // 서버가 알려준 오류 (오늘 사진 없음 등)
                    error = new JSONObject(readAll(conn.getErrorStream())).getString("error");
                }
            } catch (IOException | JSONException e) {
                e.printStackTrace();
            }
            return null;
        }

        @Override
        protected void onPostExecute(String result) {
            if (result != null) {
                textView.setText("레시피 추천 완료!");
                Intent intent = new Intent(MainActivity.this, RecipeActivity.class);
                intent.putExtra("result", result);
                startActivity(intent);
            } else if (error != null) {
                textView.setText(error);
            } else {
                textView.setText("서버에 연결할 수 없습니다.");
            }
        }
    }
    /*
    private class PutPost extends AsyncTask<String, Void, Void> {
        //...여기에 코드 추가...
    }
    */
}