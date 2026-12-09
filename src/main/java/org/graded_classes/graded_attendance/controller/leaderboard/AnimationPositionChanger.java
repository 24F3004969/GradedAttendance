package org.graded_classes.graded_attendance.controller.leaderboard;

import atlantafx.base.theme.Styles;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.Button;
import javafx.scene.layout.TilePane;

import java.net.URL;
import java.util.ArrayList;
import java.util.ResourceBundle;

public class AnimationPositionChanger implements Initializable {
    ArrayList<String> list;
    @FXML
    private TilePane root;
    LayoutAnimator layoutAnimator;

    public AnimationPositionChanger(ArrayList<String> list, LayoutAnimator layoutAnimator) {
        this.list = list;
        this.layoutAnimator = layoutAnimator;
    }

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        int id = 0;
        var ref = new Object() {
            int selectedIndex = 0;
        };
        for (var m : list) {
            Button bt = new Button(m);
            root.getChildren().add(bt);
            bt.setId(id + "");
            if (layoutAnimator.getImageIndex() == id) {
                bt.getStyleClass().add(Styles.SUCCESS);
                ref.selectedIndex = id;
            }
            bt.setOnAction(event -> {
                layoutAnimator.setImageIndex(Integer.parseInt(bt.getId()));
                Button button= (Button) root.lookup("#" + ref.selectedIndex);
                button.getStyleClass().removeLast();
                bt.getStyleClass().add(Styles.SUCCESS);
                ref.selectedIndex= Integer.parseInt(bt.getId());
            });
            id++;
        }
    }
}
