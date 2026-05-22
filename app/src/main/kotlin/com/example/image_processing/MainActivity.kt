package com.example.image_processing

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {

        super.onCreate(savedInstanceState)

        setContent {

            MaterialTheme {

                Surface(
                    modifier = Modifier.fillMaxSize()
                ) {

                    Column(

                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),

                        verticalArrangement =
                            Arrangement.spacedBy(16.dp),

                        horizontalAlignment =
                            Alignment.CenterHorizontally
                    ) {

                        Text(
                            text = "Face Processing Demo"
                        )

                        Button(

                            modifier =
                                Modifier.fillMaxWidth(),

                            onClick = {

                                startActivity(
                                    Intent(
                                        this@MainActivity,
                                        ClaheActivity::class.java
                                    )
                                )
                            }
                        ) {

                            Text("Open CLAHE")
                        }

                        Button(

                            modifier =
                                Modifier.fillMaxWidth(),

                            onClick = {

                                startActivity(
                                    Intent(
                                        this@MainActivity,
                                        GammaCorrectionActivity::class.java
                                    )
                                )
                            }
                        ) {

                            Text("Open Gamma Correction")
                        }

                        Button(

                            modifier =
                                Modifier.fillMaxWidth(),

                            onClick = {

                                startActivity(
                                    Intent(
                                        this@MainActivity,
                                        RetinexActivity::class.java
                                    )
                                )
                            }
                        ) {

                            Text("Open Retinex")
                        }

                        Button(

                            modifier =
                                Modifier.fillMaxWidth(),

                            onClick = {

                                startActivity(
                                    Intent(
                                        this@MainActivity,
                                        WhiteBalanceActivity::class.java
                                    )
                                )
                            }
                        ) {

                            Text("Open White Balance")
                        }

                        Button(

                            modifier =
                                Modifier.fillMaxWidth(),

                            onClick = {

                                startActivity(
                                    Intent(
                                        this@MainActivity,
                                        RawCameraActivity::class.java
                                    )
                                )
                            }
                        ) {

                            Text("Open Raw Camera")
                        }
                    }
                }
            }
        }
    }
}