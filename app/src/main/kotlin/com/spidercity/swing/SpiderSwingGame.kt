package com.spidercity.swing

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.InputAdapter
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.PerspectiveCamera
import com.badlogic.gdx.graphics.VertexAttributes.Usage
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.g3d.Environment
import com.badlogic.gdx.graphics.g3d.Material
import com.badlogic.gdx.graphics.g3d.Model
import com.badlogic.gdx.graphics.g3d.ModelBatch
import com.badlogic.gdx.graphics.g3d.ModelInstance
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute
import com.badlogic.gdx.graphics.g3d.environment.DirectionalLight
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.MathUtils
import com.badlogic.gdx.math.Vector2
import com.badlogic.gdx.math.Vector3
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class SpiderSwingGame : ApplicationAdapter() {

    private data class Building(
        val x: Float,
        val z: Float,
        val width: Float,
        val depth: Float,
        val height: Float
    )

    private lateinit var cam: PerspectiveCamera
    private lateinit var modelBatch: ModelBatch
    private lateinit var environment: Environment
    private lateinit var shapeRenderer: ShapeRenderer
    private lateinit var spriteBatch: SpriteBatch
    private lateinit var font: BitmapFont

    private val createdModels = mutableListOf<Model>()
    private val cityInstances = mutableListOf<ModelInstance>()
    private val buildings = mutableListOf<Building>()

    private lateinit var torso: ModelInstance
    private lateinit var head: ModelInstance
    private lateinit var leftArm: ModelInstance
    private lateinit var rightArm: ModelInstance
    private lateinit var leftLeg: ModelInstance
    private lateinit var rightLeg: ModelInstance
    private lateinit var webInstance: ModelInstance

    private val pos = Vector3(0f, 3f, 0f)
    private val vel = Vector3(0f, 0f, 0f)
    private var yaw = 0f
    private var camYaw = 0f
    private var camPitch = 18f
    private var onGround = false

    private var isSwinging = false
    private val webAnchor = Vector3()
    private var ropeLength = 20f
    private var swingTimer = 0f

    private var joyPointer = -1
    private val joyCenter = Vector2()
    private val joyPos = Vector2()
    private val joyInput = Vector2()
    private var swingPointer = -1
    private var camPointer = -1
    private val lastCamTouch = Vector2()

    private var swingBtnCenter = Vector2()
    private var jumpBtnCenter = Vector2()
    private var btnRadius = 70f

    override fun create() {
        modelBatch = ModelBatch()
        shapeRenderer = ShapeRenderer()
        spriteBatch = SpriteBatch()
        font = BitmapFont().apply { data.setScale(2.2f) }

        cam = PerspectiveCamera(68f, Gdx.graphics.width.toFloat(), Gdx.graphics.height.toFloat()).apply {
            near = 0.3f
            far = 550f
        }

        environment = Environment().apply {
            set(ColorAttribute(ColorAttribute.AmbientLight, 0.52f, 0.55f, 0.65f, 1f))
            add(DirectionalLight().set(0.95f, 0.92f, 0.85f, -0.6f, -0.9f, -0.4f))
            add(DirectionalLight().set(0.35f, 0.45f, 0.7f, 0.5f, -0.4f, 0.6f))
        }

        buildCity()
        buildSpiderMan()
        updateLayout()
        setupInput()
    }

    private fun updateLayout() {
        val w = Gdx.graphics.width.toFloat()
        val h = Gdx.graphics.height.toFloat()
        btnRadius = min(w, h) * 0.11f
        joyCenter.set(w * 0.15f, h * 0.25f)
        joyPos.set(joyCenter)
        swingBtnCenter.set(w * 0.86f, h * 0.28f)
        jumpBtnCenter.set(w * 0.72f, h * 0.18f)
    }

    private fun buildCity() {
        val mb = ModelBuilder()
        val groundModel = mb.createBox(
            700f, 1f, 700f,
            Material(ColorAttribute.createDiffuse(Color(0.14f, 0.15f, 0.18f, 1f))),
            (Usage.Position or Usage.Normal).toLong()
        )
        createdModels.add(groundModel)
        cityInstances.add(ModelInstance(groundModel, 0f, -0.5f, 0f))

        val roadMat = Material(ColorAttribute.createDiffuse(Color(0.22f, 0.23f, 0.26f, 1f)))
        val rng = Random(42)
        val gridCount = 4
        val spacing = 48f

        for (gx in -gridCount..gridCount) {
            val roadH = mb.createBox(650f, 0.12f, 14f, roadMat, (Usage.Position or Usage.Normal).toLong())
            createdModels.add(roadH)
            cityInstances.add(ModelInstance(roadH, 0f, 0.05f, gx * spacing))

            val roadV = mb.createBox(14f, 0.12f, 650f, roadMat, (Usage.Position or Usage.Normal).toLong())
            createdModels.add(roadV)
            cityInstances.add(ModelInstance(roadV, gx * spacing, 0.05f, 0f))
        }

        val palette = listOf(
            Color(0.24f, 0.28f, 0.36f, 1f),
            Color(0.32f, 0.34f, 0.39f, 1f),
            Color(0.20f, 0.25f, 0.32f, 1f),
            Color(0.36f, 0.32f, 0.30f, 1f),
            Color(0.18f, 0.24f, 0.28f, 1f)
        )
        val winMat = Material(ColorAttribute.createDiffuse(Color(0.75f, 0.88f, 1.0f, 1f)))
        val roofMat = Material(ColorAttribute.createDiffuse(Color(0.45f, 0.47f, 0.52f, 1f)))

        for (gx in -gridCount until gridCount) {
            for (gz in -gridCount until gridCount) {
                val cx = (gx + 0.5f) * spacing
                val cz = (gz + 0.5f) * spacing
                if (sqrt(cx * cx + cz * cz) < 28f) continue

                val bw = rng.nextFloat() * 10f + 16f
                val bd = rng.nextFloat() * 10f + 16f
                val bh = rng.nextFloat() * 68f + 26f
                val color = palette[rng.nextInt(palette.size)]

                val bModel = mb.createBox(
                    bw, bh, bd,
                    Material(ColorAttribute.createDiffuse(color)),
                    (Usage.Position or Usage.Normal).toLong()
                )
                createdModels.add(bModel)
                cityInstances.add(ModelInstance(bModel, cx, bh * 0.5f, cz))
                buildings.add(Building(cx, cz, bw, bd, bh))

                val bands = max(2, (bh / 14f).toInt())
                for (b in 1 until bands) {
                    val wy = b * (bh / bands)
                    val bandModel = mb.createBox(
                        bw + 0.25f, 1.4f, bd + 0.25f,
                        winMat,
                        (Usage.Position or Usage.Normal).toLong()
                    )
                    createdModels.add(bandModel)
                    cityInstances.add(ModelInstance(bandModel, cx, wy, cz))
                }

                val topModel = mb.createBox(
                    bw * 0.45f, 3.2f, bd * 0.45f,
                    roofMat,
                    (Usage.Position or Usage.Normal).toLong()
                )
                createdModels.add(topModel)
                cityInstances.add(ModelInstance(topModel, cx, bh + 1.6f, cz))
            }
        }
    }

    private fun buildSpiderMan() {
        val mb = ModelBuilder()
        val red = Material(ColorAttribute.createDiffuse(Color(0.86f, 0.12f, 0.14f, 1f)))
        val blue = Material(ColorAttribute.createDiffuse(Color(0.10f, 0.22f, 0.68f, 1f)))
        val white = Material(ColorAttribute.createDiffuse(Color(0.95f, 0.97f, 1f, 1f)))

        val torsoM = mb.createBox(0.75f, 1.05f, 0.42f, red, (Usage.Position or Usage.Normal).toLong())
        val headM = mb.createSphere(0.55f, 0.62f, 0.55f, 12, 12, red, (Usage.Position or Usage.Normal).toLong())
        val armM = mb.createBox(0.24f, 0.95f, 0.24f, blue, (Usage.Position or Usage.Normal).toLong())
        val legM = mb.createBox(0.28f, 1.05f, 0.28f, blue, (Usage.Position or Usage.Normal).toLong())
        val webM = mb.createCylinder(0.08f, 1f, 0.08f, 6, white, (Usage.Position or Usage.Normal).toLong())

        createdModels.addAll(listOf(torsoM, headM, armM, legM, webM))
        torso = ModelInstance(torsoM)
        head = ModelInstance(headM)
        leftArm = ModelInstance(armM)
        rightArm = ModelInstance(armM)
        leftLeg = ModelInstance(legM)
        rightLeg = ModelInstance(legM)
        webInstance = ModelInstance(webM)
    }

    private fun setupInput() {
        Gdx.input.inputProcessor = object : InputAdapter() {
            override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
                val y = Gdx.graphics.height - screenY.toFloat()
                val x = screenX.toFloat()

                if (Vector2.dst(x, y, swingBtnCenter.x, swingBtnCenter.y) <= btnRadius * 1.35f) {
                    swingPointer = pointer
                    startSwing()
                    return true
                }
                if (Vector2.dst(x, y, jumpBtnCenter.x, jumpBtnCenter.y) <= btnRadius * 1.25f) {
                    triggerJump()
                    return true
                }
                if (x < Gdx.graphics.width * 0.45f && joyPointer == -1) {
                    joyPointer = pointer
                    updateJoystick(x, y)
                    return true
                }
                if (camPointer == -1) {
                    camPointer = pointer
                    lastCamTouch.set(x, y)
                    return true
                }
                return false
            }

            override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
                val y = Gdx.graphics.height - screenY.toFloat()
                val x = screenX.toFloat()
                if (pointer == joyPointer) {
                    updateJoystick(x, y)
                    return true
                }
                if (pointer == camPointer) {
                    val dx = x - lastCamTouch.x
                    val dy = y - lastCamTouch.y
                    camYaw -= dx * 0.28f
                    camPitch = MathUtils.clamp(camPitch - dy * 0.2f, 5f, 55f)
                    lastCamTouch.set(x, y)
                    return true
                }
                return false
            }

            override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
                if (pointer == joyPointer) {
                    joyPointer = -1
                    joyPos.set(joyCenter)
                    joyInput.set(0f, 0f)
                }
                if (pointer == swingPointer) {
                    swingPointer = -1
                    releaseSwing()
                }
                if (pointer == camPointer) {
                    camPointer = -1
                }
                return true
            }
        }
    }

    private fun updateJoystick(x: Float, y: Float) {
        val maxR = btnRadius * 1.15f
        val dx = x - joyCenter.x
        val dy = y - joyCenter.y
        val len = sqrt(dx * dx + dy * dy)
        if (len > maxR && len > 0.001f) {
            joyPos.set(joyCenter.x + dx / len * maxR, joyCenter.y + dy / len * maxR)
            joyInput.set(dx / len, dy / len)
        } else {
            joyPos.set(x, y)
            joyInput.set(dx / maxR, dy / maxR)
        }
    }

    private fun startSwing() {
        val rad = camYaw * MathUtils.degreesToRadians
        val fwdX = -sin(rad)
        val fwdZ = -cos(rad)

        var bestScore = -1e9f
        var found = false
        val candidate = Vector3()

        for (b in buildings) {
            val anchorY = min(b.height - 2f, max(pos.y + 12f, b.height * 0.85f))
            val ax = MathUtils.clamp(pos.x, b.x - b.width * 0.5f, b.x + b.width * 0.5f)
            val az = MathUtils.clamp(pos.z, b.z - b.depth * 0.5f, b.z + b.depth * 0.5f)
            val dx = ax - pos.x
            val dy = anchorY - pos.y
            val dz = az - pos.z
            val dist = sqrt(dx * dx + dy * dy + dz * dz)
            if (dist < 10f || dist > 88f || dy < 4f) continue

            val dot = (dx * fwdX + dz * fwdZ) / dist
            val score = dot * 60f + dy * 0.9f - dist * 0.35f
            if (score > bestScore) {
                bestScore = score
                candidate.set(ax, anchorY, az)
                found = true
            }
        }

        if (found) {
            isSwinging = true
            webAnchor.set(candidate)
            ropeLength = max(8f, pos.dst(webAnchor) * 0.94f)
            swingTimer = 0f
            onGround = false
            if (vel.y < 3f) vel.y += 5f
        }
    }

    private fun releaseSwing() {
        if (isSwinging) {
            isSwinging = false
            vel.y += 6f
        }
    }

    private fun triggerJump() {
        if (onGround) {
            vel.y = 18f
            onGround = false
        } else if (isSwinging) {
            releaseSwing()
            vel.y += 10f
            val rad = camYaw * MathUtils.degreesToRadians
            vel.x += -sin(rad) * 8f
            vel.z += -cos(rad) * 8f
        } else {
            val rad = camYaw * MathUtils.degreesToRadians
            vel.x += -sin(rad) * 10f
            vel.z += -cos(rad) * 10f
            vel.y = max(vel.y + 6f, 9f)
        }
    }

    override fun render() {
        val dt = min(Gdx.graphics.deltaTime, 0.05f)
        updatePhysics(dt)
        updateCharacterPose(dt)
        updateCamera(dt)

        Gdx.gl.glViewport(0, 0, Gdx.graphics.width, Gdx.graphics.height)
        Gdx.gl.glClearColor(0.45f, 0.70f, 0.95f, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT or GL20.GL_DEPTH_BUFFER_BIT)

        modelBatch.begin(cam)
        for (inst in cityInstances) modelBatch.render(inst, environment)
        modelBatch.render(torso, environment)
        modelBatch.render(head, environment)
        modelBatch.render(leftArm, environment)
        modelBatch.render(rightArm, environment)
        modelBatch.render(leftLeg, environment)
        modelBatch.render(rightLeg, environment)
        if (isSwinging) modelBatch.render(webInstance)
        modelBatch.end()

        drawHud()
    }

    private fun updatePhysics(dt: Float) {
        val rad = camYaw * MathUtils.degreesToRadians
        val fwdX = -sin(rad)
        val fwdZ = -cos(rad)
        val rightX = cos(rad)
        val rightZ = -sin(rad)

        val moveX = fwdX * joyInput.y + rightX * joyInput.x
        val moveZ = fwdZ * joyInput.y + rightZ * joyInput.x

        vel.y -= 28f * dt

        if (isSwinging) {
            swingTimer += dt
            val pump = if (joyInput.len() > 0.1f) 32f else 18f
            vel.x += (moveX * pump + fwdX * 9f) * dt
            vel.z += (moveZ * pump + fwdZ * 9f) * dt

            pos.mulAdd(vel, dt)

            val toPlayer = Vector3(pos).sub(webAnchor)
            val dist = toPlayer.len()
            if (dist > ropeLength && dist > 0.001f) {
                val dir = toPlayer.scl(1f / dist)
                pos.set(webAnchor).mulAdd(dir, ropeLength)
                val radialVel = vel.dot(dir)
                if (radialVel > 0f) {
                    vel.mulAdd(dir, -radialVel)
                }
            }
            vel.scl(0.996f)
        } else {
            val accel = if (onGround) 55f else 22f
            vel.x += moveX * accel * dt
            vel.z += moveZ * accel * dt

            if (onGround) {
                vel.x *= 0.86f
                vel.z *= 0.86f
            } else {
                vel.x *= 0.992f
                vel.z *= 0.992f
            }

            val horizSpeed = sqrt(vel.x * vel.x + vel.z * vel.z)
            val maxSpeed = if (onGround) 16f else 52f
            if (horizSpeed > maxSpeed) {
                vel.x = vel.x / horizSpeed * maxSpeed
                vel.z = vel.z / horizSpeed * maxSpeed
            }
            pos.mulAdd(vel, dt)
        }

        onGround = false
        if (pos.y < 1.2f) {
            pos.y = 1.2f
            if (vel.y < 0f) vel.y = 0f
            onGround = true
        }

        val r = 0.7f
        for (b in buildings) {
            val minX = b.x - b.width * 0.5f - r
            val maxX = b.x + b.width * 0.5f + r
            val minZ = b.z - b.depth * 0.5f - r
            val maxZ = b.z + b.depth * 0.5f + r

            if (pos.x in minX..maxX && pos.z in minZ..maxZ) {
                if (pos.y >= b.height - 0.5f && pos.y <= b.height + 1.3f && vel.y <= 0f) {
                    pos.y = b.height + 1.2f
                    vel.y = 0f
                    onGround = true
                } else if (pos.y < b.height - 0.5f) {
                    val dLeft = pos.x - minX
                    val dRight = maxX - pos.x
                    val dFront = pos.z - minZ
                    val dBack = maxZ - pos.z
                    val minD = min(min(dLeft, dRight), min(dFront, dBack))
                    when (minD) {
                        dLeft -> { pos.x = minX; if (vel.x > 0f) vel.x = 0f }
                        dRight -> { pos.x = maxX; if (vel.x < 0f) vel.x = 0f }
                        dFront -> { pos.z = minZ; if (vel.z > 0f) vel.z = 0f }
                        else -> { pos.z = maxZ; if (vel.z < 0f) vel.z = 0f }
                    }
                }
            }
        }

        val speedXZ = sqrt(vel.x * vel.x + vel.z * vel.z)
        if (speedXZ > 0.6f) {
            val targetYaw = atan2(-vel.x, -vel.z) * MathUtils.radiansToDegrees
            yaw = MathUtils.lerpAngleDeg(yaw, targetYaw, min(1f, dt * 10f))
            if (camPointer == -1 && isSwinging) {
                camYaw = MathUtils.lerpAngleDeg(camYaw, targetYaw, min(1f, dt * 2.5f))
            }
        }
    }

    private fun updateCharacterPose(dt: Float) {
        val lean = if (isSwinging) -18f else if (!onGround) 12f else 0f

        torso.transform.idt().translate(pos.x, pos.y + 0.1f, pos.z).rotate(Vector3.Y, yaw).rotate(Vector3.X, lean)
        head.transform.idt().translate(pos.x, pos.y + 0.95f, pos.z).rotate(Vector3.Y, yaw)

        val armAngle = if (isSwinging) 145f else if (!onGround) 45f else sin(swingTimer * 8f) * 20f
        val legAngle = if (isSwinging) -32f else if (!onGround) -18f else 0f

        leftArm.transform.idt().translate(pos.x, pos.y + 0.25f, pos.z).rotate(Vector3.Y, yaw)
            .translate(-0.52f, 0.25f, 0f).rotate(Vector3.X, if (isSwinging) 30f else -armAngle)
        rightArm.transform.idt().translate(pos.x, pos.y + 0.25f, pos.z).rotate(Vector3.Y, yaw)
            .translate(0.52f, 0.25f, 0f).rotate(Vector3.X, armAngle)

        leftLeg.transform.idt().translate(pos.x, pos.y - 0.6f, pos.z).rotate(Vector3.Y, yaw)
            .translate(-0.22f, -0.25f, 0f).rotate(Vector3.X, legAngle)
        rightLeg.transform.idt().translate(pos.x, pos.y - 0.6f, pos.z).rotate(Vector3.Y, yaw)
            .translate(0.22f, -0.25f, 0f).rotate(Vector3.X, -legAngle * 0.5f)

        if (isSwinging) {
            val handPos = Vector3(pos.x, pos.y + 1.0f, pos.z)
            val mid = Vector3(handPos).add(webAnchor).scl(0.5f)
            val dir = Vector3(webAnchor).sub(handPos)
            val len = dir.len()
            val dirNorm = Vector3(dir).nor()
            webInstance.transform.idt()
                .translate(mid)
                .rotate(Vector3.Y, dirNorm)
                .scale(1f, len, 1f)
        }
    }

    private fun updateCamera(dt: Float) {
        val dist = if (isSwinging) 13.5f else 10.5f
        val radYaw = camYaw * MathUtils.degreesToRadians
        val radPitch = camPitch * MathUtils.degreesToRadians

        val camX = pos.x + sin(radYaw) * cos(radPitch) * dist
        val camY = max(2.2f, pos.y + 2.5f + sin(radPitch) * dist)
        val camZ = pos.z + cos(radYaw) * cos(radPitch) * dist

        cam.position.lerp(Vector3(camX, camY, camZ), min(1f, dt * 10f))
        cam.lookAt(pos.x, pos.y + 1.4f, pos.z)
        cam.up.set(Vector3.Y)
        cam.update()
    }

    private fun drawHud() {
        Gdx.gl.glEnable(GL20.GL_BLEND)
        shapeRenderer.begin(ShapeRenderer.ShapeType.Filled)
        shapeRenderer.setColor(1f, 1f, 1f, 0.20f)
        shapeRenderer.circle(joyCenter.x, joyCenter.y, btnRadius * 1.15f)
        shapeRenderer.setColor(1f, 1f, 1f, 0.55f)
        shapeRenderer.circle(joyPos.x, joyPos.y, btnRadius * 0.45f)

        if (isSwinging) shapeRenderer.setColor(0.95f, 0.25f, 0.25f, 0.78f)
        else shapeRenderer.setColor(0.85f, 0.15f, 0.20f, 0.50f)
        shapeRenderer.circle(swingBtnCenter.x, swingBtnCenter.y, btnRadius)

        shapeRenderer.setColor(0.18f, 0.48f, 0.92f, 0.55f)
        shapeRenderer.circle(jumpBtnCenter.x, jumpBtnCenter.y, btnRadius * 0.82f)
        shapeRenderer.end()

        spriteBatch.begin()
        font.draw(spriteBatch, "SWING", swingBtnCenter.x - 48f, swingBtnCenter.y + 10f)
        font.draw(spriteBatch, "JUMP", jumpBtnCenter.x - 40f, jumpBtnCenter.y + 10f)
        val speed = sqrt(vel.x * vel.x + vel.z * vel.z).toInt()
        font.draw(spriteBatch, "Speed: $speed m/s | Alt: ${pos.y.toInt()} m", 24f, Gdx.graphics.height - 24f)
        spriteBatch.end()
    }

    override fun resize(width: Int, height: Int) {
        cam.viewportWidth = width.toFloat()
        cam.viewportHeight = height.toFloat()
        cam.update()
        updateLayout()
    }

    override fun dispose() {
        modelBatch.dispose()
        shapeRenderer.dispose()
        spriteBatch.dispose()
        font.dispose()
        createdModels.forEach { it.dispose() }
    }
}
