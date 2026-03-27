<<<<<<< Updated upstream
package com.miniprojects.learnandassessportal.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateMediaStatusRequest {
    private Boolean webcamReady;
    private Boolean screenReady;
    private String screenFrameBase64;
    private String reason;
=======
package com.miniprojects.learnandassessportal.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateMediaStatusRequest {
    private Boolean webcamReady;
    private Boolean screenReady;
    private String screenFrameBase64;
    private String reason;
>>>>>>> Stashed changes
}