package es.ua.eps.r2d2app.opengl

import android.content.Context
import android.graphics.BitmapFactory
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import es.ua.eps.r2d2app.R
import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

class MyGLRenderer(private val context: Context) : GLSurfaceView.Renderer {

    private val projectionMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    private var rotationY = 0f
    private var headRotationY = 0f
    private var zoomValue = -6f

    // SHADERS:
    private var r2d2TextureId: Int = -1

    private val vertexShaderCode = """
    uniform mat4 uMVPMatrix;
    uniform mat4 uModelMatrix;
    attribute vec4 vPosition;
    attribute vec3 vNormal;
    attribute vec2 vTexCoord;
    varying vec3 vNormalOut;
    varying vec2 vTexCoordOut;
    varying vec3 vPosWorld;

    void main() {
        gl_Position = uMVPMatrix * vPosition;
        vNormalOut = mat3(uModelMatrix) * vNormal;
        vTexCoordOut = vTexCoord;
        vPosWorld = vec3(uModelMatrix * vPosition);
    }
""".trimIndent()

    private val fragmentShaderCode = """
    precision mediump float;    uniform sampler2D uTexture;
    uniform vec3 uLightPos;
    varying vec3 vNormalOut;
    varying vec2 vTexCoordOut;
    varying vec3 vPosWorld;

    void main() {
        vec3 normal = normalize(vNormalOut);
        vec3 lightDir = normalize(uLightPos - vPosWorld);
        
        // Iluminación Lambert
        float diff = max(dot(normal, lightDir), 0.0);
        
        // Aumentar la luz ambiente para que los colores brillen (0.5 o 0.6)
        float ambient = 0.5; 
        
        vec4 texColor = texture2D(uTexture, vTexCoordOut);
        
        
        gl_FragColor = vec4(texColor.rgb * (diff + ambient), texColor.a);
    }
""".trimIndent()

    private var program: Int = 0
    private var bodyMesh: Mesh? = null
    private var headMesh: Mesh? = null

    override fun onSurfaceCreated(unused: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0.1f, 0.1f, 0.1f, 1.0f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)

        val vertexShader = loadShader(GLES20.GL_VERTEX_SHADER, vertexShaderCode)
        val fragmentShader = loadShader(GLES20.GL_FRAGMENT_SHADER, fragmentShaderCode)
        program = GLES20.glCreateProgram().also {
            GLES20.glAttachShader(it, vertexShader)
            GLES20.glAttachShader(it, fragmentShader)
            GLES20.glLinkProgram(it)
        }

        loadObjModel("r2d2.obj")

        r2d2TextureId = loadTexture(context, R.drawable.r2d2_final)
    }

    override fun onDrawFrame(unused: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glUseProgram(program)

        // Activar la textura única una sola vez para todo el dibujo
        val texHandle = GLES20.glGetUniformLocation(program, "uTexture")
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, r2d2TextureId)
        GLES20.glUniform1i(texHandle, 0)

        // Configuración de la cámara
        Matrix.setLookAtM(viewMatrix, 0, 0f, 1.2f, zoomValue, 0f, 1.2f, 0f, 0f, 1f, 0f)
        // 1. MATRIZ DEL CUERPO (Y BASE DEL ROBOT)
        Matrix.setIdentityM(modelMatrix, 0)

        // A. Rotación con el dedo (Giro sobre el suelo)
        Matrix.rotateM(modelMatrix, 0, rotationY, 0f, 1f, 0f)

        // B. INCLINACIÓN NATURAL
        Matrix.rotateM(modelMatrix, 0, -18f, 1f, 0f, 0f)

        // Configurar posición de la luz (ej: arriba a la derecha)
        val lightPosHandle = GLES20.glGetUniformLocation(program, "uLightPos")
        GLES20.glUniform3f(lightPosHandle, 3.0f, 8.0f, 10.0f)

        // Dibujamos el cuerpo
        drawPart(bodyMesh, modelMatrix)

        // 2. MATRIZ DE LA CABEZA (JERARQUÍA HEREDADA)
        val headMatrix = modelMatrix.copyOf()

        // C. PIVOTE DE LA CABEZA (Altura del cuello)
        val alturaCuello = 2.26f


        Matrix.translateM(headMatrix, 0, 0f, alturaCuello, 0f)
        Matrix.rotateM(headMatrix, 0, headRotationY, 0f, 1f, 0f)
        Matrix.translateM(headMatrix, 0, 0f, -alturaCuello, 0f)

        // Dibujamos la cabeza
        drawPart(headMesh, headMatrix)
    }

    // Función para cargar una textura desde drawable
    private fun loadTexture(context: Context, resourceId: Int): Int {
        val textureHandle = IntArray(1)
        GLES20.glGenTextures(1, textureHandle, 0)
        val options = BitmapFactory.Options().apply { inScaled = false }
        val bitmap = BitmapFactory.decodeResource(context.resources, resourceId, options)

        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureHandle[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)

        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
        bitmap.recycle()
        return textureHandle[0]
    }


    private fun drawPart(mesh: Mesh?, matrix: FloatArray) {
        if (mesh == null) return

        val mvpHandle = GLES20.glGetUniformLocation(program, "uMVPMatrix")
        val modelMatrixHandle = GLES20.glGetUniformLocation(program, "uModelMatrix") // Añadido para iluminación

        Matrix.multiplyMM(mvpMatrix, 0, projectionMatrix, 0, viewMatrix, 0)
        Matrix.multiplyMM(mvpMatrix, 0, mvpMatrix, 0, matrix, 0)

        GLES20.glUniformMatrix4fv(mvpHandle, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(modelMatrixHandle, 1, false, matrix, 0)

        // Posiciones
        val posHandle = GLES20.glGetAttribLocation(program, "vPosition")
        GLES20.glEnableVertexAttribArray(posHandle)
        GLES20.glVertexAttribPointer(posHandle, 3, GLES20.GL_FLOAT, false, 0, mesh.vertices)

        // Normales
        val normHandle = GLES20.glGetAttribLocation(program, "vNormal")
        GLES20.glEnableVertexAttribArray(normHandle)
        GLES20.glVertexAttribPointer(normHandle, 3, GLES20.GL_FLOAT, false, 0, mesh.normals)

        // TEXTURAS (UVs)
        val texCoordHandle = GLES20.glGetAttribLocation(program, "vTexCoord")
        GLES20.glEnableVertexAttribArray(texCoordHandle)
        GLES20.glVertexAttribPointer(texCoordHandle, 2, GLES20.GL_FLOAT, false, 0, mesh.texCoords)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, mesh.vertexCount)
    }

    private fun loadObjModel(fileName: String) {
        val tempV = mutableListOf<Float>()
        val tempVT = mutableListOf<Float>() // Nueva lista para UVs
        val tempVN = mutableListOf<Float>()

        var currV = mutableListOf<Float>()
        var currVT = mutableListOf<Float>() // Nueva lista actual
        var currVN = mutableListOf<Float>()
        var currName = ""

        try {
            val reader = BufferedReader(InputStreamReader(context.assets.open("models/$fileName")))
            reader.forEachLine { line ->
                val t = line.split("\\s+".toRegex()).filter { it.isNotEmpty() }
                if (t.isNotEmpty()) {
                    when (t[0]) {
                        "o" -> {
                            saveCurrentMesh(currName, currV, currVN, currVT)
                            currName = t[1]
                            currV = mutableListOf(); currVN = mutableListOf(); currVT = mutableListOf()
                        }
                        "v" -> { tempV.add(t[1].toFloat()); tempV.add(t[2].toFloat()); tempV.add(t[3].toFloat()) }
                        "vt" -> { tempVT.add(t[1].toFloat()); tempVT.add(1f - t[2].toFloat()) } // Invertimos Y de la UV
                        "vn" -> { tempVN.add(t[1].toFloat()); tempVN.add(t[2].toFloat()); tempVN.add(t[3].toFloat()) }
                        "f" -> {
                            for (i in 1..3) {
                                val parts = t[i].split("/")
                                // Vértices
                                val vIdx = (parts[0].toInt() - 1) * 3
                                currV.add(tempV[vIdx]); currV.add(tempV[vIdx+1]); currV.add(tempV[vIdx+2])

                                // Texturas (UV)
                                if (parts.size > 1 && parts[1].isNotEmpty()) {
                                    val vtIdx = (parts[1].toInt() - 1) * 2
                                    currVT.add(tempVT[vtIdx]); currVT.add(tempVT[vtIdx+1])
                                } else {
                                    currVT.add(0f); currVT.add(0f)
                                }

                                // Normales
                                if (parts.size > 2 && parts[2].isNotEmpty()) {
                                    val vnIdx = (parts[2].toInt() - 1) * 3
                                    currVN.add(tempVN[vnIdx]); currVN.add(tempVN[vnIdx+1]); currVN.add(tempVN[vnIdx+2])
                                }
                            }
                        }
                    }
                }
            }
            saveCurrentMesh(currName, currV, currVN, currVT)
        } catch (e: Exception) { e.printStackTrace() }
    }

    private fun saveCurrentMesh(name: String, v: List<Float>, n: List<Float>, vt: List<Float>) {
        if (v.isEmpty()) return
        val normals = if (n.isEmpty()) FloatArray(v.size) else n.toFloatArray()
        val uvs = if (vt.isEmpty()) FloatArray((v.size / 3) * 2) else vt.toFloatArray()

        val mesh = createMesh(v.toFloatArray(), normals, uvs)

        if (name.contains("Base", true) || name.contains("Cuerpo", true)) bodyMesh = mesh
        else if (name.contains("Head", true) || name.contains("Cabeza", true)) headMesh = mesh
    }

    private fun createMesh(v: FloatArray, n: FloatArray, vt: FloatArray): Mesh {
        fun toBuf(fa: FloatArray) = ByteBuffer.allocateDirect(fa.size * 4).run {
            order(ByteOrder.nativeOrder()); asFloatBuffer().apply { put(fa); position(0) }
        }
        return Mesh(toBuf(v), toBuf(n), toBuf(vt), v.size / 3)
    }

    override fun onSurfaceChanged(unused: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        Matrix.perspectiveM(projectionMatrix, 0, 45f, width.toFloat() / height.toFloat(), 0.1f, 100f)
    }

    private fun loadShader(type: Int, shaderCode: String) = GLES20.glCreateShader(type).also {
        GLES20.glShaderSource(it, shaderCode); GLES20.glCompileShader(it)
    }

    fun setRotation(rot: Float) { rotationY = rot }
    fun setHeadRotation(rot: Float) { headRotationY = rot }
    fun setZoom(z: Float) {
        zoomValue = -10.0f / z
    }

    class Mesh(val vertices: FloatBuffer, val normals: FloatBuffer, val texCoords: FloatBuffer, val vertexCount: Int)

}