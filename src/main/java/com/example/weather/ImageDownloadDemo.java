package com.example.weather;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;

public class ImageDownloadDemo {
    private static final int COUNT = 400;
    private static final int MAX_IN_FLIGHT = 10;
    private static final String imageUrl = "https://encrypted-tbn0.gstatic.com/images?q=tbn:ANd9GcTJcH7T9Gy2SL-j7sczXKQuPlhOkLNiXpdXAZDeGbAC4g&s=10";

    public static void main(String[] args) throws Exception {
        String url = args.length == 0 ? imageUrl : args[0];
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(20))
                .GET()
                .build();

        try (HttpClient client = HttpClient.newHttpClient()) {
            int status = client.send(request, HttpResponse.BodyHandlers.discarding())
                    .statusCode();
            if (status != 200) {
                throw new IOException("Image URL returned HTTP " + status);
            }

            System.out.println("Bắt đầu tải tuần tự " + COUNT + " lượt");
            long start = System.nanoTime();
            int sequentialOk = downloadSequentially(client, request);
            double sequentialMs = (System.nanoTime() - start) / 1_000_000.0;

            System.out.println("Bắt đầu tải bằng event loop " + COUNT + " lượt");
            start = System.nanoTime();
            int concurrentOk = downloadWithEventLoop(client, request);
            double concurrentMs = (System.nanoTime() - start) / 1_000_000.0;

            System.out.printf("Sequential: %d/%d OK, %.1f ms%n",
                    sequentialOk, COUNT, sequentialMs);
            System.out.printf("Event loop: %d/%d OK, %.1f ms%n",
                    concurrentOk, COUNT, concurrentMs);

            if (sequentialOk == COUNT && concurrentOk == COUNT) {
                System.out.printf("Sequential / event loop: %.2fx%n",
                        sequentialMs / concurrentMs);
            }
        }
    }
    
    private static int downloadSequentially(HttpClient client, HttpRequest request) throws InterruptedException {
        int successes = 0;

        for (int i = 0; i < COUNT; i++) {
            try {
                var response = client.send(request, HttpResponse.BodyHandlers.discarding());
                if (response.statusCode() == 200) {
                    successes++;
                }
            } catch (IOException error) {
                System.err.println(error.getMessage());
                
            }

        }
        return successes;
    }
    
    private static int downloadWithEventLoop(HttpClient client, HttpRequest request) throws InterruptedException{
        var pending = new ArrayDeque<Integer>();
        for(int i =0; i< COUNT; i++){
            pending.addLast(i);
        }

        BlockingQueue<DownloadFinished> events = new LinkedBlockingQueue<>();
        int inFlight = 0;
        int success = 0;
        
        while(!pending.isEmpty() || inFlight > 0){
            while( inFlight < MAX_IN_FLIGHT && !pending.isEmpty()){
                int id = pending.removeFirst();
                
                client.sendAsync(request, HttpResponse.BodyHandlers.discarding())
                        .whenComplete((response, error) -> {
                            int status = error == null ? response.statusCode() : 0;
                            events.add(new DownloadFinished(id, status, error));
                        });
                inFlight++;
                System.out.printf(
                        "Gửi #%d | đang xử lý: %d | còn chờ gửi: %d%n",
                        id, inFlight, pending.size()
                );
            }
            
            DownloadFinished event = events.take();
            inFlight--;
            System.out.printf(
                    "Xong #%d | status: %d | đang xử lý: %d%n",
                    event.id(), event.status(), inFlight
            );
            
            if(event.status() ==200){
                success++;
            } else{
                String reason = event.error() ==null ? "HTTP " + event.status : event.error.getMessage();
                System.err.println("failed" + reason);
            }
        }
        return success;
        
    }
    
    private record DownloadFinished(int id, int status, Throwable error){}

}
