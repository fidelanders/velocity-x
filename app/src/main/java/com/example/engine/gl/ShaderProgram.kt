package com.example.engine.gl

import android.opengl.GLES20

class ShaderProgram {
    val programId: Int
    val aPositionLoc: Int
    val aNormalLoc: Int
    val aColorLoc: Int
    val uMvpMatrixLoc: Int
    val uModelMatrixLoc: Int
    val uColorTintLoc: Int
    val uEmissiveLoc: Int
    val uSpecularStrengthLoc: Int
    val uCameraPosLoc: Int
    val uFogColorLoc: Int
    val uFogNearFarLoc: Int
    val uSunColorLoc: Int
    val uSkyColorLoc: Int

    init {
        val vertexShader = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER_SRC)
        val fragmentShader = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER_SRC)
        programId = GLES20.glCreateProgram().also { prog ->
            GLES20.glAttachShader(prog, vertexShader)
            GLES20.glAttachShader(prog, fragmentShader)
            GLES20.glLinkProgram(prog)
            val linkStatus = IntArray(1)
            GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, linkStatus, 0)
            if (linkStatus[0] == 0) {
                val log = GLES20.glGetProgramInfoLog(prog)
                GLES20.glDeleteProgram(prog)
                throw IllegalStateException("Shader link failed: $log")
            }
        }
        GLES20.glDeleteShader(vertexShader)
        GLES20.glDeleteShader(fragmentShader)

        aPositionLoc = GLES20.glGetAttribLocation(programId, "aPosition")
        aNormalLoc = GLES20.glGetAttribLocation(programId, "aNormal")
        aColorLoc = GLES20.glGetAttribLocation(programId, "aColor")
        uMvpMatrixLoc = GLES20.glGetUniformLocation(programId, "uMvpMatrix")
        uModelMatrixLoc = GLES20.glGetUniformLocation(programId, "uModelMatrix")
        uColorTintLoc = GLES20.glGetUniformLocation(programId, "uColorTint")
        uEmissiveLoc = GLES20.glGetUniformLocation(programId, "uEmissive")
        uSpecularStrengthLoc = GLES20.glGetUniformLocation(programId, "uSpecularStrength")
        uCameraPosLoc = GLES20.glGetUniformLocation(programId, "uCameraPos")
        uFogColorLoc = GLES20.glGetUniformLocation(programId, "uFogColor")
        uFogNearFarLoc = GLES20.glGetUniformLocation(programId, "uFogNearFar")
        uSunColorLoc = GLES20.glGetUniformLocation(programId, "uSunColor")
        uSkyColorLoc = GLES20.glGetUniformLocation(programId, "uSkyColor")
    }

    fun use() {
        GLES20.glUseProgram(programId)
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val compiled = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            val log = GLES20.glGetShaderInfoLog(shader)
            GLES20.glDeleteShader(shader)
            throw IllegalStateException("Shader compile failed: $log")
        }
        return shader
    }

    companion object {
        private const val VERTEX_SHADER_SRC = """
            uniform mat4 uMvpMatrix;
            uniform mat4 uModelMatrix;

            attribute vec3 aPosition;
            attribute vec3 aNormal;
            attribute vec4 aColor;

            varying vec3 vWorldPos;
            varying vec3 vWorldNormal;
            varying vec4 vColor;

            void main() {
                vec4 worldPos = uModelMatrix * vec4(aPosition, 1.0);
                vWorldPos = worldPos.xyz;
                vWorldNormal = normalize((uModelMatrix * vec4(aNormal, 0.0)).xyz);
                vColor = aColor;
                gl_Position = uMvpMatrix * vec4(aPosition, 1.0);
            }
        """

        private const val FRAGMENT_SHADER_SRC = """
            precision mediump float;

            uniform vec4 uColorTint;
            uniform float uEmissive;
            uniform float uSpecularStrength;
            uniform vec3 uCameraPos;
            uniform vec3 uFogColor;
            uniform vec2 uFogNearFar;
            uniform vec3 uSunColor;
            uniform vec3 uSkyColor;

            varying vec3 vWorldPos;
            varying vec3 vWorldNormal;
            varying vec4 vColor;

            void main() {
                vec3 baseColor = vColor.rgb * uColorTint.rgb;
                vec3 normal = normalize(vWorldNormal);

                // Bright high-angle sunlit illumination + sky/ground hemisphere bounce
                vec3 sunDir = normalize(vec3(0.42, 0.86, 0.28));
                float ndotl = max(dot(normal, sunDir), 0.0);
                float hemi = normal.y * 0.5 + 0.5;
                vec3 groundBounce = vec3(0.28, 0.30, 0.34);
                vec3 ambient = mix(groundBounce, uSkyColor * 0.72 + vec3(0.18), hemi);

                // Crisp glossy Blinn-Phong sun reflection + Fresnel metallic paint rim
                vec3 viewDir = normalize(uCameraPos - vWorldPos);
                vec3 halfVec = normalize(sunDir + viewDir);
                float spec = pow(max(dot(normal, halfVec), 0.0), 36.0) * 0.75 * uSpecularStrength;
                float fresnel = pow(1.0 - max(dot(normal, viewDir), 0.0), 3.0) * 0.28 * uSpecularStrength;

                vec3 litColor = baseColor * (ambient + uSunColor * ndotl * 0.92)
                    + uSunColor * spec
                    + uSkyColor * fresnel;

                vec3 finalColor = mix(litColor, baseColor * (1.0 + uEmissive * 0.35), clamp(uEmissive, 0.0, 1.0));

                // Smooth daylight aerial haze
                float dist = length(uCameraPos - vWorldPos);
                float fogFactor = clamp((dist - uFogNearFar.x) / (uFogNearFar.y - uFogNearFar.x), 0.0, 1.0);
                vec3 fogged = mix(finalColor, uFogColor, fogFactor * fogFactor);

                gl_FragColor = vec4(fogged, vColor.a * uColorTint.a);
            }
        """
    }
}
