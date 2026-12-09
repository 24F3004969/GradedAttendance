package org.graded_classes.graded_attendance.controller.leaderboard;

import javafx.animation.FadeTransition;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.scene.layout.Pane;
import javafx.util.Duration;


public class LayoutAnimator {
    private final Pane[] nodes;
    private int imgIndex = 0;
    private final Pane pane;
    LeaderboardLoader leaderboardLoader;
    private Timeline animation;
    private FadeTransition currentFade;
    public LayoutAnimator(Pane pane, LeaderboardLoader leaderboardLoader,Pane... nodes) {
        this.nodes = nodes;
        this.pane = pane;
        this.leaderboardLoader = leaderboardLoader;
    }


    public void animate() {
        if (nodes == null || nodes.length == 0) {
            return;
        }

        // Prevent duplicate timelines if animate() is called again.
        if (animation != null) {
            animation.stop();
        }

        imgIndex = Math.clamp(imgIndex, 0, nodes.length - 1);

        pane.getChildren().removeAll(nodes);
        pane.getChildren().add(nodes[imgIndex]);

        animation = getTimeline();
        animation.playFromStart();
    }

    private Timeline getTimeline() {
        EventHandler<ActionEvent> eventHandler = e -> {
            if (imgIndex < nodes.length - 1) {
                pane.getChildren().remove(nodes[imgIndex]);
                imgIndex++;
                pane.getChildren().add(nodes[imgIndex]);
                FadeTransition ft = new FadeTransition(Duration.seconds(2), nodes[imgIndex]);
                ft.setFromValue(0);
                ft.setToValue(1);
                ft.play();
            } else if (imgIndex == nodes.length - 1) {
                imgIndex = 0;
                pane.getChildren().remove(nodes[nodes.length - 1]);
                pane.getChildren().add(nodes[imgIndex]);
                FadeTransition ft = new FadeTransition(Duration.seconds(2), nodes[imgIndex]);
                ft.setFromValue(0);
                ft.setToValue(1);
                ft.play();
            }
        };
        return getDefaultTimeline(eventHandler);
    }
    /**
     * Safely changes the currently displayed image/layout.
     *
     * @param newIndex desired index, from 0 to nodes.length - 1
     * @return true when the index was changed, otherwise false
     */
    public boolean setImageIndex(int newIndex) {
        if (nodes == null || nodes.length == 0) {
            return false;
        }

        if (newIndex < 0 || newIndex >= nodes.length) {
            System.err.println("Invalid image index: " + newIndex + ". Valid range: 0 to " + (nodes.length - 1));
            return false;
        }

        if (newIndex == imgIndex && pane.getChildren().contains(nodes[newIndex])) {
            return true;
        }

        boolean wasRunning = animation != null && animation.getStatus() == Timeline.Status.RUNNING;

        if (animation != null) {
            animation.pause();
        }

        if (currentFade != null) {
            currentFade.stop();
        }

        // Remove every managed node to avoid duplicate children.
        pane.getChildren().removeAll(nodes);

        imgIndex = newIndex;
        Pane selectedNode = nodes[imgIndex];

        selectedNode.setOpacity(0);
        pane.getChildren().add(selectedNode);

        currentFade = new FadeTransition(Duration.seconds(2), selectedNode);
        currentFade.setFromValue(0);
        currentFade.setToValue(1);

        currentFade.setOnFinished(event -> {
            selectedNode.setOpacity(1);

            if (wasRunning && animation != null) {
                // Restart the timing so the selected layout remains visible for its complete duration.
                animation.playFromStart();
            }
        });

        currentFade.playFromStart();
        return true;
    }

    public int getImageIndex() {
        return imgIndex;
    }
    private Timeline getDefaultTimeline(EventHandler<ActionEvent> eventHandler) {
        KeyFrame[] keyFrames = new KeyFrame[nodes.length];
        int index = 0;
        double previous_duration = leaderboardLoader.defaultAnimationDuration.firstEntry().getValue().layoutDuration;
        keyFrames[0] = new KeyFrame(Duration.seconds(previous_duration), eventHandler);
        System.out.println(leaderboardLoader.defaultAnimationDuration);
        for (var key : leaderboardLoader.defaultAnimationDuration.keySet()) {
            if (index != 0) {
                keyFrames[index] = new KeyFrame(Duration.seconds(leaderboardLoader.defaultAnimationDuration.get(key).layoutDuration + previous_duration), eventHandler);
                previous_duration = leaderboardLoader.defaultAnimationDuration.get(key).layoutDuration + previous_duration;
            }
            index++;
        }
        Timeline animation = new Timeline(keyFrames);
        animation.setCycleCount(Timeline.INDEFINITE);
        return animation;
    }
}