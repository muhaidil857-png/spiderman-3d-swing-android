package com.spidercity.swing

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.InputAdapter
import com.badlogic.gdx.Preferences
import com.badlogic.gdx.audio.Sound
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.PerspectiveCamera
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.VertexAttributes.Usage
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.g3d.Environment
import com.badlogic.gdx.graphics.g3d.Material
import com.badlogic.gdx.graphics.g3d.Model
import com.badlogic.gdx.graphics.g3d.ModelBatch
import com.badlogic.gdx.graphics.g3d.ModelInstance
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute
import com.badlogic.gdx.graphics.g3d.attributes.TextureAttribute
import com.badlogic.gdx.graphics.g3d.environment.DirectionalLight
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.MathUtils
import com.badlogic.gdx.math.Vector2
import com.badlogic.gdx.math.Vector3
import kotlin.math.abs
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

    private data class MissionToken(
        val position: Vector3,
        val instance: ModelInstance,
        var collected: Boolean = false
    )

    private data class TrafficCar(
        val instance: ModelInstance,
        val horizontal: Boolean,
        val lane: Float,
        var coordinate: Float,
        val speed: Float
    )

    private data class PatrolDrone(
        val position: Vector3,
        val instance: ModelInstance,
        var active: Boolean = true,
        val phase: Float
    )

    private lateinit var cam: PerspectiveCamera
    private lateinit var modelBatch: ModelBatch
    private lateinit var environment: Environment
    private lateinit var shapeRenderer: ShapeRenderer
    private lateinit var spriteBatch: SpriteBatch
    private lateinit var font: BitmapFont

    private val createdModels = mutableListOf<Model>()
    private val createdTextures = mutableListOf<Texture>()
    private val cityInstances = mutableListOf<ModelInstance>()
    private val alwaysVisibleInstances = mutableSetOf<ModelInstance>()
    private val buildings = mutableListOf<Building>()
    private val missionTokens = mutableListOf<MissionToken>()
    private val trafficCars = mutableListOf<TrafficCar>()
    private val patrolDrones = mutableListOf<PatrolDrone>()
    private var dronesDefeated = 0
    private var attackCooldown = 0f
    private lateinit var progressPrefs: Preferences
    private val renderPosition = Vector3()
    private var tokensCollected = 0
    private var playerLevel = 1
    private var missionElapsed = 0f
    private var missionComplete = false

    private var sfxSwing: Sound? = null
    private var sfxJump: Sound? = null
    private var sfxLand: Sound? = null

    private lateinit var torso: ModelInstance
    private lateinit var pelvis: ModelInstance
    private lateinit var head: ModelInstance
    private lateinit var chestEmblem: ModelInstance
    private lateinit var eyeLeft: ModelInstance
    private lateinit var eyeRight: ModelInstance
    private lateinit var leftUpperArm: ModelInstance
    private lateinit var leftForearm: ModelInstance
    private lateinit var rightUpperArm: ModelInstance
    private lateinit var rightForearm: ModelInstance
    private lateinit var leftThigh: ModelInstance
    private lateinit var leftShin: ModelInstance
    private lateinit var rightThigh: ModelInstance
    private lateinit var rightShin: ModelInstance
    private lateinit var webInstance: ModelInstance

    private val pos = Vector3(0f, 3f, 0f)
    private val vel = Vector3(0f, 0f, 0f)
    private var yaw = 0f
    private var camYaw = 0f
    private var camPitch = 18f
    private var onGround = false

    // Strictly 2x jump mechanic
    private var jumpsRemaining = 2

    // Wall crawling mechanic
    private var isWallCrawling = false
    private var crawlingBuilding: Building? = null
    private val wallNormal = Vector3(0f, 0f, 1f)
    private var crawlAnimTime = 0f

    // Web swinging mechanic
    private var isSwinging = false
    private val webAnchor = Vector3()
    private var ropeLength = 20f
    private var animTimer = 0f

    // Touch controls
    private var joyPointer = -1
    private val joyCenter = Vector2()
    private val joyPos = Vector2()
    private val joyInput = Vector2()
    private var swingPointer = -1
    private var camPointer = -1
    private val lastCamTouch = Vector2()

    private var swingBtnCenter = Vector2()
    private var jumpBtnCenter = Vector2()
    private var attackBtnCenter = Vector2()
    private var btnRadius = 70f

    override fun create() {
        modelBatch = ModelBatch()
        shapeRenderer = ShapeRenderer()
        spriteBatch = SpriteBatch()
        font = BitmapFont().apply { data.setScale(2.1f) }
        progressPrefs = Gdx.app.getPreferences("spider-swing-progress")

        cam = PerspectiveCamera(68f, Gdx.graphics.width.toFloat(), Gdx.graphics.height.toFloat()).apply {
            near = 0.3f
            far = 550f
        }

        environment = Environment().apply {
            set(ColorAttribute(ColorAttribute.AmbientLight, 0.56f, 0.58f, 0.68f, 1f))
            add(DirectionalLight().set(0.95f, 0.92f, 0.85f, -0.6f, -0.9f, -0.4f))
            add(DirectionalLight().set(0.35f, 0.45f, 0.7f, 0.5f, -0.4f, 0.6f))
        }

        loadSounds()
        buildCity()
        buildTraffic()
        buildMissionTokens()
        buildPatrolDrones()
        buildSpiderMan()
        updateLayout()
        setupInput()
    }

    private fun loadSounds() {
        sfxSwing = loadSoundSafe("sfx/whoosh.wav")
        sfxJump = loadSoundSafe("sfx/swipe.wav")
        sfxLand = loadSoundSafe("sfx/boom.wav")
    }

    private fun loadSoundSafe(path: String): Sound? {
        return try {
            if (Gdx.files.internal(path).exists()) Gdx.audio.newSound(Gdx.files.internal(path)) else null
        } catch (_: Exception) {
            null
        }
    }

    private fun loadPublicTextureOrFallback(path: String, fallback: () -> Texture): Texture {
        return try {
            if (Gdx.files.internal(path).exists()) {
                Texture(Gdx.files.internal(path)).apply {
                    setWrap(Texture.TextureWrap.Repeat, Texture.TextureWrap.Repeat)
                    setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
                    createdTextures.add(this)
                }
            } else {
                fallback()
            }
        } catch (_: Exception) {
            fallback()
        }
    }

    private fun makeAsphaltTexture(): Texture {
        val pm = Pixmap(128, 128, Pixmap.Format.RGBA8888)
        val rng = Random(7)
        for (y in 0 until 128) {
            for (x in 0 until 128) {
                val n = 0.16f + rng.nextFloat() * 0.06f
                pm.setColor(n, n, n + 0.02f, 1f)
                pm.drawPixel(x, y)
            }
        }
        pm.setColor(0.85f, 0.72f, 0.2f, 1f)
        pm.fillRectangle(61, 8, 6, 44)
        pm.fillRectangle(61, 76, 6, 44)
        return Texture(pm).apply {
            pm.dispose()
            setWrap(Texture.TextureWrap.Repeat, Texture.TextureWrap.Repeat)
            createdTextures.add(this)
        }
    }

    private fun makeBuildingTexture(base: Color, winLit: Color, winDark: Color): Texture {
        val pm = Pixmap(128, 128, Pixmap.Format.RGBA8888)
        pm.setColor(base)
        pm.fill()
        val rng = Random((base.r * 1000 + base.g * 100).toInt())
        for (row in 0 until 8) {
            for (col in 0 until 8) {
                val lit = rng.nextFloat() > 0.35f
                pm.setColor(if (lit) winLit else winDark)
                pm.fillRectangle(col * 16 + 3, row * 16 + 3, 10, 11)
            }
        }
        return Texture(pm).apply {
            pm.dispose()
            setWrap(Texture.TextureWrap.Repeat, Texture.TextureWrap.Repeat)
            createdTextures.add(this)
        }
    }

    private fun makeSuitTexture(isRed: Boolean): Texture {
        val pm = Pixmap(128, 128, Pixmap.Format.RGBA8888)
        if (isRed) {
            pm.setColor(0.84f, 0.10f, 0.14f, 1f)
            pm.fill()
            pm.setColor(0.15f, 0.04f, 0.06f, 0.85f)
            for (i in 0 until 128 step 16) {
                pm.drawLine(i, 0, i, 127)
                pm.drawLine(0, i, 127, i)
            }
            pm.setColor(0.08f, 0.08f, 0.10f, 1f)
            pm.fillCircle(64, 64, 12)
        } else {
            pm.setColor(0.09f, 0.22f, 0.66f, 1f)
            pm.fill()
            pm.setColor(0.05f, 0.12f, 0.40f, 0.5f)
            for (i in 0 until 128 step 12) {
                pm.drawLine(i, 0, i, 127)
            }
        }
        return Texture(pm).apply {
            pm.dispose()
            setWrap(Texture.TextureWrap.Repeat, Texture.TextureWrap.Repeat)
            createdTextures.add(this)
        }
    }

    private fun updateLayout() {
        val w = Gdx.graphics.width.toFloat()
        val h = Gdx.graphics.height.toFloat()
        btnRadius = min(w, h) * 0.11f
        joyCenter.set(w * 0.15f, h * 0.25f)
        joyPos.set(joyCenter)
        swingBtnCenter.set(w * 0.86f, h * 0.28f)
        jumpBtnCenter.set(w * 0.72f, h * 0.18f)
        attackBtnCenter.set(w * 0.86f, h * 0.54f)
    }

    private fun buildCity() {
        val mb = ModelBuilder()
        val attrs = (Usage.Position or Usage.Normal or Usage.TextureCoordinates).toLong()

        val asphaltTex = loadPublicTextureOrFallback("textures/asphalt.jpg") { makeAsphaltTexture() }
        val groundMat = Material(TextureAttribute.createDiffuse(asphaltTex))
        val roadMat = Material(TextureAttribute.createDiffuse(asphaltTex), ColorAttribute.createDiffuse(0.75f, 0.75f, 0.78f, 1f))

        val groundModel = mb.createBox(700f, 1f, 700f, groundMat, attrs)
        createdModels.add(groundModel)
        val groundInstance = ModelInstance(groundModel, 0f, -0.5f, 0f)
        cityInstances.add(groundInstance)
        alwaysVisibleInstances.add(groundInstance)

        val rng = Random(42)
        val gridCount = 4
        val spacing = 48f

        for (gx in -gridCount..gridCount) {
            val roadH = mb.createBox(650f, 0.12f, 14f, roadMat, attrs)
            createdModels.add(roadH)
            val horizontalRoad = ModelInstance(roadH, 0f, 0.05f, gx * spacing)
            cityInstances.add(horizontalRoad)
            alwaysVisibleInstances.add(horizontalRoad)

            val roadV = mb.createBox(14f, 0.12f, 650f, roadMat, attrs)
            createdModels.add(roadV)
            val verticalRoad = ModelInstance(roadV, gx * spacing, 0.05f, 0f)
            cityInstances.add(verticalRoad)
            alwaysVisibleInstances.add(verticalRoad)
        }

        val buildingMats = listOf(
            Material(TextureAttribute.createDiffuse(makeBuildingTexture(Color(0.18f, 0.22f, 0.30f, 1f), Color(0.80f, 0.90f, 1f, 1f), Color(0.10f, 0.14f, 0.20f, 1f)))),
            Material(TextureAttribute.createDiffuse(makeBuildingTexture(Color(0.28f, 0.30f, 0.35f, 1f), Color(1.0f, 0.92f, 0.70f, 1f), Color(0.14f, 0.15f, 0.18f, 1f)))),
            Material(TextureAttribute.createDiffuse(makeBuildingTexture(Color(0.34f, 0.25f, 0.22f, 1f), Color(0.95f, 0.85f, 0.68f, 1f), Color(0.16f, 0.12f, 0.12f, 1f)))),
            Material(TextureAttribute.createDiffuse(makeBuildingTexture(Color(0.16f, 0.24f, 0.28f, 1f), Color(0.70f, 0.92f, 0.98f, 1f), Color(0.08f, 0.13f, 0.16f, 1f))))
        )
        val roofMat = Material(ColorAttribute.createDiffuse(Color(0.42f, 0.44f, 0.48f, 1f)))

        for (gx in -gridCount until gridCount) {
            for (gz in -gridCount until gridCount) {
                val cx = (gx + 0.5f) * spacing
                val cz = (gz + 0.5f) * spacing
                if (sqrt(cx * cx + cz * cz) < 28f) continue

                val bw = rng.nextFloat() * 10f + 16f
                val bd = rng.nextFloat() * 10f + 16f
                val bh = rng.nextFloat() * 68f + 26f
                val mat = buildingMats[rng.nextInt(buildingMats.size)]

                val bModel = mb.createBox(bw, bh, bd, mat, attrs)
                createdModels.add(bModel)
                cityInstances.add(ModelInstance(bModel, cx, bh * 0.5f, cz))
                buildings.add(Building(cx, cz, bw, bd, bh))

                val topModel = mb.createBox(bw * 0.45f, 3.2f, bd * 0.45f, roofMat, (Usage.Position or Usage.Normal).toLong())
                createdModels.add(topModel)
                cityInstances.add(ModelInstance(topModel, cx, bh + 1.6f, cz))
            }
        }
    }

    private fun buildTraffic() {
        val mb = ModelBuilder()
        val carMaterials = listOf(
            Material(ColorAttribute.createDiffuse(Color(0.78f, 0.12f, 0.10f, 1f))),
            Material(ColorAttribute.createDiffuse(Color(0.12f, 0.30f, 0.78f, 1f))),
            Material(ColorAttribute.createDiffuse(Color(0.88f, 0.82f, 0.62f, 1f)))
        )
        val carModels = carMaterials.map { material ->
            mb.createBox(4.2f, 1.45f, 2.15f, material, (Usage.Position or Usage.Normal).toLong())
                .also { createdModels.add(it) }
        }
        val lanes = listOf(-192f, -96f, 0f, 96f, 192f)
        lanes.forEachIndexed { index, lane ->
            val horizontalInstance = ModelInstance(carModels[index % carModels.size])
            trafficCars.add(TrafficCar(horizontalInstance, true, lane, -210f + index * 22f, 8f + index % 3))
            cityInstances.add(horizontalInstance)
            val verticalInstance = ModelInstance(carModels[(index + 1) % carModels.size])
            trafficCars.add(TrafficCar(verticalInstance, false, lane, 210f - index * 25f, -(8f + index % 3)))
            cityInstances.add(verticalInstance)
        }
    }

    private fun updateTraffic(dt: Float) {
        trafficCars.forEach { car ->
            car.coordinate += car.speed * dt
            if (car.coordinate > 220f) car.coordinate = -220f
            if (car.coordinate < -220f) car.coordinate = 220f
            if (car.horizontal) {
                car.instance.transform.setToTranslation(car.coordinate, 0.78f, car.lane)
            } else {
                car.instance.transform.setToTranslation(car.lane, 0.78f, car.coordinate)
                    .rotate(Vector3.Y, 90f)
            }
        }
    }

    private fun buildPatrolDrones() {
        val mb = ModelBuilder()
        val droneMaterial = Material(ColorAttribute.createDiffuse(Color(0.72f, 0.18f, 0.22f, 1f)))
        val droneModel = mb.createSphere(2.1f, 1.35f, 2.1f, 10, 8, droneMaterial, (Usage.Position or Usage.Normal).toLong())
        createdModels.add(droneModel)
        buildings.filterIndexed { index, _ -> index % 11 == 2 }.take(5).forEachIndexed { index, building ->
            val p = Vector3(building.x + 7f, building.height + 8f, building.z + 4f)
            patrolDrones.add(PatrolDrone(p, ModelInstance(droneModel).apply { transform.setToTranslation(p) }, phase = index * 1.3f))
        }
        dronesDefeated = progressPrefs.getInteger("drones", 0).coerceIn(0, patrolDrones.size)
        patrolDrones.forEachIndexed { index, drone -> drone.active = index >= dronesDefeated }
    }

    private fun attackNearbyDrone() {
        if (attackCooldown > 0f) return
        val target = patrolDrones.filter { it.active }
            .minByOrNull { it.position.dst2(pos) }
        if (target != null && target.position.dst2(pos) <= 22f * 22f) {
            target.active = false
            dronesDefeated++
            progressPrefs.putInteger("drones", dronesDefeated)
            progressPrefs.flush()
            attackCooldown = 0.65f
        } else {
            attackCooldown = 0.25f
        }
    }

    private fun updatePatrolDrones(dt: Float) {
        attackCooldown = max(0f, attackCooldown - dt)
        patrolDrones.forEach { drone ->
            if (!drone.active) return@forEach
            val bob = sin(animTimer * 2f + drone.phase) * 0.8f
            drone.instance.transform.idt()
                .translate(drone.position.x, drone.position.y + bob, drone.position.z)
                .rotate(Vector3.Y, (animTimer * 55f + drone.phase * 40f) % 360f)
        }
    }

    private fun buildMissionTokens() {
        val mb = ModelBuilder()
        val tokenMaterial = Material(ColorAttribute.createDiffuse(Color(1f, 0.72f, 0.12f, 1f)))
        val tokenModel = mb.createSphere(
            1.35f, 1.35f, 1.35f, 12, 12, tokenMaterial,
            (Usage.Position or Usage.Normal).toLong()
        )
        createdModels.add(tokenModel)

        // Rooftop route: tokens are placed on separated buildings to encourage swinging.
        buildings.filterIndexed { index, _ -> index % 5 == 1 }.take(10).forEach { building ->
            val p = Vector3(building.x, building.height + 3.2f, building.z)
            missionTokens.add(MissionToken(p, ModelInstance(tokenModel).apply {
                transform.setToTranslation(p)
            }))
        }
        tokensCollected = progressPrefs.getInteger("tokens", 0).coerceIn(0, missionTokens.size)
        missionTokens.forEachIndexed { index, token -> token.collected = index < tokensCollected }
        playerLevel = 1 + tokensCollected / 3
        missionComplete = missionTokens.isNotEmpty() && tokensCollected >= missionTokens.size
    }

    private fun buildSpiderMan() {
        val mb = ModelBuilder()
        val attrs = (Usage.Position or Usage.Normal or Usage.TextureCoordinates).toLong()
        val redTex = makeSuitTexture(true)
        val blueTex = makeSuitTexture(false)

        val redMat = Material(TextureAttribute.createDiffuse(redTex))
        val blueMat = Material(TextureAttribute.createDiffuse(blueTex))
        val whiteMat = Material(ColorAttribute.createDiffuse(Color(0.96f, 0.98f, 1f, 1f)))
        val emblemMat = Material(ColorAttribute.createDiffuse(Color(0.035f, 0.035f, 0.045f, 1f)))

        val torsoM = mb.createBox(0.72f, 0.85f, 0.40f, redMat, attrs)
        val pelvisM = mb.createBox(0.62f, 0.30f, 0.36f, blueMat, attrs)
        val headM = mb.createSphere(0.50f, 0.58f, 0.50f, 14, 14, redMat, attrs)
        val eyeM = mb.createBox(0.14f, 0.10f, 0.08f, whiteMat, (Usage.Position or Usage.Normal).toLong())
        val emblemM = mb.createSphere(0.34f, 0.40f, 0.08f, 10, 8, emblemMat, (Usage.Position or Usage.Normal).toLong())
        val upperArmM = mb.createBox(0.22f, 0.48f, 0.22f, redMat, attrs)
        val forearmM = mb.createBox(0.20f, 0.48f, 0.20f, blueMat, attrs)
        val thighM = mb.createBox(0.26f, 0.52f, 0.26f, blueMat, attrs)
        val shinM = mb.createBox(0.24f, 0.52f, 0.24f, redMat, attrs)
        val webM = mb.createCylinder(0.07f, 1f, 0.07f, 6, whiteMat, (Usage.Position or Usage.Normal).toLong())

        createdModels.addAll(listOf(torsoM, pelvisM, headM, eyeM, emblemM, upperArmM, forearmM, thighM, shinM, webM))
        torso = ModelInstance(torsoM)
        pelvis = ModelInstance(pelvisM)
        head = ModelInstance(headM)
        chestEmblem = ModelInstance(emblemM)
        eyeLeft = ModelInstance(eyeM)
        eyeRight = ModelInstance(eyeM)
        leftUpperArm = ModelInstance(upperArmM)
        leftForearm = ModelInstance(forearmM)
        rightUpperArm = ModelInstance(upperArmM)
        rightForearm = ModelInstance(forearmM)
        leftThigh = ModelInstance(thighM)
        leftShin = ModelInstance(shinM)
        rightThigh = ModelInstance(thighM)
        rightShin = ModelInstance(shinM)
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
                if (Vector2.dst(x, y, attackBtnCenter.x, attackBtnCenter.y) <= btnRadius * 1.1f) {
                    attackNearbyDrone()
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
        isWallCrawling = false
        crawlingBuilding = null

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
            onGround = false
            if (vel.y < 3f) vel.y += 5f
            sfxSwing?.play(0.75f)
        }
    }

    private fun releaseSwing() {
        if (isSwinging) {
            isSwinging = false
            vel.y += 6f
        }
    }

    private fun triggerJump() {
        if (isWallCrawling) {
            isWallCrawling = false
            crawlingBuilding = null
            vel.set(wallNormal.x * 14f, 16f, wallNormal.z * 14f)
            jumpsRemaining = 1
            sfxJump?.play(0.8f)
            return
        }

        if (isSwinging) {
            releaseSwing()
            vel.y += 10f
            val rad = camYaw * MathUtils.degreesToRadians
            vel.x += -sin(rad) * 8f
            vel.z += -cos(rad) * 8f
            jumpsRemaining = 1
            sfxJump?.play(0.8f)
            return
        }

        if (jumpsRemaining > 0) {
            if (onGround) {
                vel.y = 18f
                onGround = false
                jumpsRemaining = 1
            } else {
                vel.y = 16.5f
                val rad = camYaw * MathUtils.degreesToRadians
                vel.x += -sin(rad) * 6f
                vel.z += -cos(rad) * 6f
                jumpsRemaining = 0
            }
            sfxJump?.play(0.8f)
        }
    }

    override fun render() {
        val dt = min(Gdx.graphics.deltaTime, 0.05f)
        updatePhysics(dt)
        updateTraffic(dt)
        updatePatrolDrones(dt)
        updateMission(dt)
        updateCharacterPose(dt)
        updateCamera(dt)

        Gdx.gl.glViewport(0, 0, Gdx.graphics.width, Gdx.graphics.height)
        Gdx.gl.glClearColor(0.45f, 0.70f, 0.95f, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT or GL20.GL_DEPTH_BUFFER_BIT)

        modelBatch.begin(cam)
        for (inst in cityInstances) {
            inst.transform.getTranslation(renderPosition)
            if (inst in alwaysVisibleInstances || renderPosition.dst2(pos) < 260f * 260f) modelBatch.render(inst, environment)
        }
        for (token in missionTokens) if (!token.collected) modelBatch.render(token.instance, environment)
        for (drone in patrolDrones) if (drone.active) modelBatch.render(drone.instance, environment)
        modelBatch.render(torso, environment)
        modelBatch.render(pelvis, environment)
        modelBatch.render(head, environment)
        modelBatch.render(chestEmblem, environment)
        modelBatch.render(eyeLeft, environment)
        modelBatch.render(eyeRight, environment)
        modelBatch.render(leftUpperArm, environment)
        modelBatch.render(leftForearm, environment)
        modelBatch.render(rightUpperArm, environment)
        modelBatch.render(rightForearm, environment)
        modelBatch.render(leftThigh, environment)
        modelBatch.render(leftShin, environment)
        modelBatch.render(rightThigh, environment)
        modelBatch.render(rightShin, environment)
        if (isSwinging) modelBatch.render(webInstance)
        modelBatch.end()

        drawHud()
    }

    private fun updateMission(dt: Float) {
        if (!missionComplete) missionElapsed += dt
        missionTokens.forEachIndexed { index, token ->
            if (token.collected) return@forEachIndexed
            val bob = sin(missionElapsed * 2.4f + index * 0.7f) * 0.35f
            token.instance.transform.idt()
                .translate(token.position.x, token.position.y + bob, token.position.z)
                .rotate(Vector3.Y, (missionElapsed * 65f + index * 31f) % 360f)
            if (pos.dst2(token.position) < 10f) {
                token.collected = true
                tokensCollected++
                playerLevel = 1 + tokensCollected / 3
                progressPrefs.putInteger("tokens", tokensCollected)
                progressPrefs.flush()
                if (tokensCollected >= missionTokens.size) missionComplete = true
            }
        }
    }

    private fun updatePhysics(dt: Float) {
        animTimer += dt
        val rad = camYaw * MathUtils.degreesToRadians
        val fwdX = -sin(rad)
        val fwdZ = -cos(rad)
        val rightX = cos(rad)
        val rightZ = -sin(rad)

        val moveX = fwdX * joyInput.y + rightX * joyInput.x
        val moveZ = fwdZ * joyInput.y + rightZ * joyInput.x

        if (isWallCrawling) {
            val b = crawlingBuilding
            if (b == null) {
                isWallCrawling = false
            } else {
                jumpsRemaining = 2
                vel.set(0f, 0f, 0f)
                val climbSpeed = 12f
                val tangentX = -wallNormal.z
                val tangentZ = wallNormal.x

                pos.y += joyInput.y * climbSpeed * dt
                pos.x += tangentX * joyInput.x * climbSpeed * dt
                pos.z += tangentZ * joyInput.x * climbSpeed * dt
                if (joyInput.len() > 0.1f) crawlAnimTime += dt * 10f

                val r = 0.7f
                val minX = b.x - b.width * 0.5f - r
                val maxX = b.x + b.width * 0.5f + r
                val minZ = b.z - b.depth * 0.5f - r
                val maxZ = b.z + b.depth * 0.5f + r

                if (abs(wallNormal.x) > 0.5f) {
                    pos.z = MathUtils.clamp(pos.z, minZ + 0.1f, maxZ - 0.1f)
                } else {
                    pos.x = MathUtils.clamp(pos.x, minX + 0.1f, maxX - 0.1f)
                }

                if (pos.y >= b.height) {
                    isWallCrawling = false
                    crawlingBuilding = null
                    pos.y = b.height + 1.2f
                    pos.x -= wallNormal.x * 1.4f
                    pos.z -= wallNormal.z * 1.4f
                    onGround = true
                } else if (pos.y <= 1.2f) {
                    isWallCrawling = false
                    crawlingBuilding = null
                    pos.y = 1.2f
                    onGround = true
                }
                yaw = atan2(wallNormal.x, wallNormal.z) * MathUtils.radiansToDegrees
                return
            }
        }

        vel.y -= 28f * dt

        if (isSwinging) {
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
                if (radialVel > 0f) vel.mulAdd(dir, -radialVel)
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

        val prevInAir = !onGround
        onGround = false
        if (pos.y < 1.2f) {
            if (prevInAir && vel.y < -8f) sfxLand?.play(0.6f)
            pos.y = 1.2f
            if (vel.y < 0f) vel.y = 0f
            onGround = true
            jumpsRemaining = 2
        }

        val r = 0.7f
        for (b in buildings) {
            val minX = b.x - b.width * 0.5f - r
            val maxX = b.x + b.width * 0.5f + r
            val minZ = b.z - b.depth * 0.5f - r
            val maxZ = b.z + b.depth * 0.5f + r

            if (pos.x in minX..maxX && pos.z in minZ..maxZ) {
                if (pos.y >= b.height - 0.5f && pos.y <= b.height + 1.3f && vel.y <= 0f) {
                    if (prevInAir && vel.y < -8f) sfxLand?.play(0.6f)
                    pos.y = b.height + 1.2f
                    vel.y = 0f
                    onGround = true
                    jumpsRemaining = 2
                } else if (pos.y < b.height - 0.5f) {
                    val dLeft = pos.x - minX
                    val dRight = maxX - pos.x
                    val dFront = pos.z - minZ
                    val dBack = maxZ - pos.z
                    val minD = min(min(dLeft, dRight), min(dFront, dBack))
                    when (minD) {
                        dLeft -> { pos.x = minX; wallNormal.set(-1f, 0f, 0f); if (vel.x > 0f) vel.x = 0f }
                        dRight -> { pos.x = maxX; wallNormal.set(1f, 0f, 0f); if (vel.x < 0f) vel.x = 0f }
                        dFront -> { pos.z = minZ; wallNormal.set(0f, 0f, -1f); if (vel.z > 0f) vel.z = 0f }
                        else -> { pos.z = maxZ; wallNormal.set(0f, 0f, 1f); if (vel.z < 0f) vel.z = 0f }
                    }
                    if (!onGround && !isSwinging && pos.y > 2.2f) {
                        isWallCrawling = true
                        crawlingBuilding = b
                        jumpsRemaining = 2
                        vel.set(0f, 0f, 0f)
                        sfxLand?.play(0.45f)
                        break
                    }
                }
            }
        }

        val speedXZ = sqrt(vel.x * vel.x + vel.z * vel.z)
        if (speedXZ > 0.6f && !isWallCrawling) {
            val targetYaw = atan2(-vel.x, -vel.z) * MathUtils.radiansToDegrees
            yaw = MathUtils.lerpAngleDeg(yaw, targetYaw, min(1f, dt * 10f))
            if (camPointer == -1 && isSwinging) {
                camYaw = MathUtils.lerpAngleDeg(camYaw, targetYaw, min(1f, dt * 2.5f))
            }
        }
    }

    private fun updateCharacterPose(dt: Float) {
        val speedXZ = sqrt(vel.x * vel.x + vel.z * vel.z)
        val pitchBody = when {
            isWallCrawling -> 0f
            isSwinging -> -20f
            !onGround -> 12f
            else -> 0f
        }

        torso.transform.idt().translate(pos.x, pos.y + 0.15f, pos.z).rotate(Vector3.Y, yaw).rotate(Vector3.X, pitchBody)
        pelvis.transform.idt().translate(pos.x, pos.y - 0.38f, pos.z).rotate(Vector3.Y, yaw).rotate(Vector3.X, pitchBody)
        head.transform.idt().translate(pos.x, pos.y + 0.90f, pos.z).rotate(Vector3.Y, yaw)
        chestEmblem.transform.idt().translate(pos.x, pos.y + 0.22f, pos.z).rotate(Vector3.Y, yaw)
            .translate(0f, 0f, -0.235f).scale(0.72f, 0.78f, 0.35f)

        eyeLeft.transform.idt().translate(pos.x, pos.y + 0.94f, pos.z).rotate(Vector3.Y, yaw)
            .translate(-0.12f, 0f, -0.23f).rotate(Vector3.Z, 16f)
        eyeRight.transform.idt().translate(pos.x, pos.y + 0.94f, pos.z).rotate(Vector3.Y, yaw)
            .translate(0.12f, 0f, -0.23f).rotate(Vector3.Z, -16f)

        val armSwing = when {
            isWallCrawling -> sin(crawlAnimTime) * 40f
            isSwinging -> 150f
            onGround && speedXZ > 1f -> sin(animTimer * 12f) * 35f
            !onGround -> 40f
            else -> 0f
        }
        val legSwing = when {
            isWallCrawling -> cos(crawlAnimTime) * 35f
            isSwinging -> -35f
            onGround && speedXZ > 1f -> sin(animTimer * 12f) * 40f
            !onGround -> -22f
            else -> 0f
        }

        leftUpperArm.transform.idt().translate(pos.x, pos.y + 0.40f, pos.z).rotate(Vector3.Y, yaw)
            .translate(-0.48f, 0f, 0f).rotate(Vector3.X, if (isSwinging) 25f else -armSwing).translate(0f, -0.20f, 0f)
        leftForearm.transform.idt().set(leftUpperArm.transform).translate(0f, -0.44f, 0f)

        rightUpperArm.transform.idt().translate(pos.x, pos.y + 0.40f, pos.z).rotate(Vector3.Y, yaw)
            .translate(0.48f, 0f, 0f).rotate(Vector3.X, armSwing).translate(0f, -0.20f, 0f)
        rightForearm.transform.idt().set(rightUpperArm.transform).translate(0f, -0.44f, 0f)

        leftThigh.transform.idt().translate(pos.x, pos.y - 0.52f, pos.z).rotate(Vector3.Y, yaw)
            .translate(-0.20f, 0f, 0f).rotate(Vector3.X, legSwing).translate(0f, -0.24f, 0f)
        leftShin.transform.idt().set(leftThigh.transform).translate(0f, -0.48f, 0f)

        rightThigh.transform.idt().translate(pos.x, pos.y - 0.52f, pos.z).rotate(Vector3.Y, yaw)
            .translate(0.20f, 0f, 0f).rotate(Vector3.X, if (isSwinging) -15f else -legSwing).translate(0f, -0.24f, 0f)
        rightShin.transform.idt().set(rightThigh.transform).translate(0f, -0.48f, 0f)

        if (isSwinging) {
            val handPos = Vector3(pos.x, pos.y + 1.0f, pos.z)
            val mid = Vector3(handPos).add(webAnchor).scl(0.5f)
            val dir = Vector3(webAnchor).sub(handPos)
            val len = dir.len()
            val dirNorm = Vector3(dir).nor()
            webInstance.transform.idt().translate(mid).rotate(Vector3.Y, dirNorm).scale(1f, len, 1f)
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
        shapeRenderer.setColor(0.12f, 0.72f, 0.48f, 0.62f)
        shapeRenderer.circle(attackBtnCenter.x, attackBtnCenter.y, btnRadius * 0.82f)
        shapeRenderer.end()

        spriteBatch.begin()
        font.draw(spriteBatch, "SWING", swingBtnCenter.x - 48f, swingBtnCenter.y + 10f)
        font.draw(spriteBatch, "JUMP", jumpBtnCenter.x - 40f, jumpBtnCenter.y + 10f)
        font.draw(spriteBatch, "WEB", attackBtnCenter.x - 34f, attackBtnCenter.y + 10f)
        val speed = sqrt(vel.x * vel.x + vel.z * vel.z).toInt()
        val state = when {
            isWallCrawling -> "WALL CRAWL"
            isSwinging -> "SWINGING"
            onGround -> "GROUND"
            else -> "AIR (Jump: $jumpsRemaining)"
        }
        font.draw(spriteBatch, "$state | $speed m/s | Alt: ${pos.y.toInt()} m", 24f, Gdx.graphics.height - 24f)
        val missionText = if (missionComplete) "CITY PATROL COMPLETE!" else "CITY PATROL: $tokensCollected/${missionTokens.size} SIGNALS"
        font.draw(spriteBatch, "$missionText   LVL $playerLevel   TIME ${missionElapsed.toInt()}s", 24f, Gdx.graphics.height - 58f)
        font.draw(spriteBatch, if (missionComplete) "All signals secured. Explore the city freely." else "Collect the golden signal orbs across the rooftops.", 24f, Gdx.graphics.height - 90f)
        font.draw(spriteBatch, "TRAFFIC ${trafficCars.size} | DRONES $dronesDefeated/${patrolDrones.size}", 24f, Gdx.graphics.height - 122f)
        font.draw(spriteBatch, "WEB: tap near a patrol drone to disable it", 24f, Gdx.graphics.height - 154f)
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
        sfxSwing?.dispose()
        sfxJump?.dispose()
        sfxLand?.dispose()
        createdModels.forEach { it.dispose() }
        createdTextures.forEach { it.dispose() }
    }
}
