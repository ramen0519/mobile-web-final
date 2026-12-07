package com.example.imageviewdemo;

import android.os.Bundle;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public class RecipeActivity extends AppCompatActivity {
    TextView textRecipe;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_recipe);
        textRecipe = (TextView)findViewById(R.id.textRecipe);
        TextView textUser = (TextView)findViewById(R.id.textUser);
        textUser.setText("로그인 : " + getSharedPreferences("login", MODE_PRIVATE).getString("username", "")); // 로그인한 아이디

        // 목록 화면에서 받은 서버 응답 (JSON)
        String result = getIntent().getStringExtra("result");
        try {
            JSONArray recipes = new JSONObject(result).getJSONArray("recipes");
            StringBuilder text = new StringBuilder();
            for (int i = 0; i < recipes.length(); i++) {
                JSONObject recipe = recipes.getJSONObject(i);
                text.append("[").append(i + 1).append("] ").append(recipe.getString("name")).append("\n");
                text.append("쓰는 재료: ").append(join(recipe.getJSONArray("ingredients"))).append("\n");
                text.append("더 필요한 재료: ").append(join(recipe.getJSONArray("extra"))).append("\n");
                text.append("만드는 법\n");
                JSONArray steps = recipe.getJSONArray("steps");
                for (int j = 0; j < steps.length(); j++) {
                    text.append(j + 1).append(") ").append(steps.getString(j)).append("\n");
                }
                text.append("\n");
            }
            textRecipe.setText(text.toString());
        } catch (JSONException e) {
            e.printStackTrace();
            textRecipe.setText("레시피를 읽을 수 없습니다.");
        }
    }

    // 재료 목록을 쉼표로 이어 붙임 (없으면 "없음")
    String join(JSONArray ary) throws JSONException {
        if (ary.length() == 0) return "없음";
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < ary.length(); i++) {
            if (i > 0) result.append(", ");
            result.append(ary.getString(i));
        }
        return result.toString();
    }
}
