# PAMGuard's deep learning module

Note: this module requires an internet connection upon first use to download correct libraries. 

## Overview

PAMGuard's deep learning module allows users to deploy a large variety of deep learning models natively in PAMGuard. It is core module, fully integrated into PAMGuard's display and data management system and can be used in real time or for post processing data. It can therefore be used as a classifier for almost any acoustic signal and can integrate into multiple types of acoustic analysis workflows, for example post analysis of recorder data or used as part of real time localisation workflow. 

## How it works

The deep learning module accepts raw data from different types of data sources, e.g. from the Sound Acquisition module, clicks and clips. It segments data into equal sized chunks with a specified overlap. Each chunk is passed through a set of transforms which convert the data into a format which is accepted by the specified deep learning model. These transforms are either manually set up by the user or, if a specific type of framework has been used to train a deep learning model, then can be automatically set up by PAMGuard. Currently there are three implemented frameworks

![](resources/deep_learning_module_process.png)

_A diagram of how the deep learning module works in PAMGuard. An input waveform is segmented into chunks. A series of transforms are applied to each chunk creating the input for the deep learning model. The transformed chunks are sent to the model. The results from the model are saved and can be viewed in real time (e.g. mitigation) or in post processing (e.g. data from SoundTraps)._

### Generic Model

A generic model allows a user to load any model compatible with the [djl](https://djl.ai/) (PyTorch (JIT), Tenserflow, ONXX) library and then manually set up a series of transforms using PAMGuard's transform library. It is recommended that users use an existing framework instead of a generic model as these models will automatically generate the required transforms. 

### AnimalSpot

[ANIMAL-SPOT](https://github.com/ChristianBergler/ANIMAL-SPOT) is a deep learning based framework which was initially designed for [killer whale sound detection]((https://github.com/ChristianBergler/ORCA-SPOT)) in noise heavy underwater recordings (see [Bergler et al. (2019)](https://www.nature.com/articles/s41598-019-47335-w)). It has now been expanded to a be species independent framework for training acoustic deep learning models using [PyTorch]( https://pytorch.org/) and Python. Imported AnimalSpot models will automatically set up their own data transforms and output classes. 

### Ketos

[Ketos](https://meridian.cs.dal.ca/2015/04/12/ketos/) is an acoustic deep learning framework based on Tensorflow and developed by [MERIDIAN]( https://meridian.cs.dal.ca/). It has excellent resources and tutorials and Python libraries can be installed easily via pip. Imported Ketos (.ktpb) models will automatically set up their own data transforms and output classes. 

### Koogu

[Koogu ](https://shyamblast.github.io/Koogu/en/stable/) is a Python package which allows users to train a deep learning model. Koogu helps users by integrating with some frequency used annotation programs and provides tools to train and test classifiers. Imported Koogu models (.kgu) will automatically set up their own data transforms and output classes.

### PAMGuardZip

PAMGuard zip models consist of a deep learning model (either a Tensorflow saved_model.pb or PyTorch **.py model) alongside a PAMGuard metdata file (*.pdtf*) within a zip archive. The metadata file contains all the information needed for PAMGaurd to set up the model. PAMGuard will import the zip file, decompress it and search for the relevent deep learning model and metadata file then set up all settings accordingly. This framework allows users to easily share pre-tested PAMGuard compatible models. 

## Creating an instance of the module

The module can be added from the _File>  Add modules > Classifier > Raw deep learning classifier_ menu or by right clicking in the data model. More than one instance of the module can be added if multiple deep learning models are required. 

## Module settings

The module settings are opened by selecting the  _Settings > Raw deep learning classifier_ menu. The main settings pane is shown below and is split into three sections, _Raw Sound Data_, _Segmentation_ and _Deep Learning Model_

![](resources/deep_leanring_module_help.png)

_The main settings pane for the deep learning module with descriptions_

### Raw Sound Data

The deep learning module accepts any raw data source i.e., any data source that contains raw waveform data e.g. clicks, clips and Ishmael detections. Note that the module accepts whislte and moan detections but only if a delphinID classifier has been loaded. 

If the data is continuous, e.g. from the Sound Acquisition module then deep learning detections are saved to PAMGuard's data management system if they pass a user defined prediction threshold. The raw waveform data for segments which pass prediction threshold is saved and the detection is annotated with the deep prediction results. 

If the data source is an existing detection data stream, e.g. clicks or clips, then the deep learning results are saved as an annotation attached each detection. The data is segmented in exactly the same way as continuous data and thus, depending on the length of raw data within the detection, there can be more than one prediction per detection.

Channel grouping controls are used to arrange channels into groups. Channels in the same group are saved together for downstream processes. So, for example if channels 0 and 2 are in a group, then the raw waveform data from both channel 0 and 2 will be saved and can be used in downstream processes, e.g., for localisation. 

### Segmentation

The segmentation section defines how the raw data is segmented. Some deep learning models require a specific segment size and others can be run with different segment sizes. The _Window Length_ is the size of the segment in samples. The _Hop Length_ is the overlap (from the start of the segment) in samples. A _Hop Length_ which is the same as the segment length means no overlap. If a prediction passes threshold, then the raw data from segments is saved to PAMGuard binary files. If concurrent segments pass a prediction threshold, then they are saved as one data unit. The _Max. re-merge_ is the maximum number of segments that can form a single data unit before a new data unit is automatically created. 

### Deep Learning Model

The deep learning model section is used to select the deep learning model. The drop down menu is used to select the framework the model is from e.g. Generic model. Note that each model type has a unique user interface which appears just below the drop down menu -  currently these all look fairly similar. 

All frameworks require a model file to be selected using the browse button (File icon). A wait icon will appear and the model will be loaded. If the deep learning model loading is successful then the filename of the model will appear (e.g.  saved_model.pb)

_Note: when a model is first loaded, the computer must be connected to the internet as PAMGuard will download the correct libraries for the computer to open the specific model. On Windows machine these libraries are found in a hidden folder called ai.djl. in the user account folder._

Once the model has loaded there some unique options depending on the currently selected framework. 

#### Generic Model

A generic model must be set up via the _Advanced_ menu button. 

![](resources/advanced_settings_generic_1.png)

_Before a sound segment can be classified it must be converted into a format suitable for the deep learning model. This is achieved by a list of *transforms* which convert a raw sound data into an appropriate format. Usually this involves converting to a spectrogram image and then performing a series of noise reductions and interpolation step. For the generic model users either have to manually add transforms and input the correct settings for each, or load a transforms *.pgtr setting file_

The _Model Transforms_ tab in the advanced menu pane allows a user to set up a set of transforms. The _Add transfrom_ + button adds a transforms and these can be dragged in order using the drag handles on the left of each transform. Each transform has it's own settings pane which can be expanded to show transform specific settings. The bottom of the advanced settings pane shows a preview of the data that will be input into the deep learning model, including the shape of the input data e.g. a 100x50 image. 

![](resources/advanced_settings_generic_2.png)

_The Model Settings tab allows the model inputs and outputs to be defined_

The _Model Settings_ tab allows the model input shape and output shape/classes to be defined. Most models will have metadata on the input and output data and these can be set by selecting the  _Use default model shape_ and _Use default model out_ switches respectively. Otherwise,  the input and output shape and the output classes must be defined manually

The import and export buttons on the bottom of the advanced settings pane can be used to export and import settings for the generic model. This means that users do not have to manually set up transforms and input and output data whenever settings up a new PAMGuard data model and allow easier sharing of classifiers amongst researchers. 

#### Koogu, Ketos, AnimalSpot, PAMGuard zip and delphinID models

If using a deep learning model from a supported framework then all transforms are automatically set up. The transforms can be viewed and altered via the Advanced menu button but in the majority of cases these settings should not be used. For some models, it is advisable to select "Use default segment length" to change the _Window length_ to the default for the selected model. 

![](resources/advanced_settings_animalspot_1.png)

_An AnimalSpot, Ketos or other supported deep learning model will automatically create a list of transforms with the appropriate settings. These is no need to use the advanced pane but it is there in case users wish to change transform settings for some reason_

#### Transforms which need a longer time window (contparams)

Some models use transforms which need more data than a single segment, for example a 60 second running median used to remove background noise. A transform in a model's JSON metadata can have an optional `contparams` object alongside its `params`. For example

```
{
  "name": "median_equalizer",
  "params": {"window_duration": 30.0},
  "contparams": {"timewindow": 30.0, "lookahead": 5.0}
}
```

* `timewindow` is the length of the time window of data, in seconds, that the transform uses, including the lookahead. If it is missing then the transform's own window (e.g. `window_duration`) is used.
* `lookahead` (optional, default 0) is the amount of data after the segment, in seconds, that the transform uses. The window therefore uses (`timewindow` - `lookahead`) seconds of data before the segment. A segment cannot be classified until the lookahead has arrived so **results are delayed by the lookahead**. A lookahead of zero gives a trailing window with no delay.

When a model has a transform with `contparams` the deep learning module keeps a buffer of the raw sound data for each channel, built from the segments, so the segment overlap does not matter. Segments wait until there is `lookahead` seconds of data after them. The transforms before the `contparams` transform are then calculated on the segment plus up to (`timewindow` - `lookahead`) seconds of data before it and `lookahead` seconds after it. The `contparams` transform then uses all of this data, e.g. the median equalizer calculates the median over the 25 seconds before and 5 seconds after each time bin, and its output is trimmed back to the segment for the rest of the transforms and the model. This means the segment length and hop can be set as normal. If there is less data than the time window, e.g. when processing starts, before a gap in the data or at the end of the data, the transform uses whatever data is available. The buffer is cleared when processing starts and whenever there is a gap in the data.

Note that

* The results will differ from a model in Python which uses a different window, e.g. a window centred on each time bin. Models should be tested to see how much this matters and to choose a window and lookahead.
* Only the median equalizer has a dedicated continuous implementation. Other transforms with `contparams` are calculated over the whole time window and then trimmed.
* If there is more than one `contparams` transform then the buffer holds the sum of their time windows and the delay is the sum of their lookaheads.
* The data must be continuous raw sound data split into segments, e.g. from the Sound Acquisition module. Continuous transforms are not suitable for classifying detections such as clicks.
* Older versions of PAMGuard ignore `contparams` and calculate the transform on each segment.

The North Atlantic minke whale detector (model_NAMW_20240523_cont.ktpb in the PAMGuard test resources) is an example. The original Python detector uses a 60 second window centred on each time bin. In PAMGuard the model uses a 30 second window with a 5 second lookahead, which agrees with the Python detector 90% of the time and delays results by 5 seconds.

### Exanmple Models

Example models are selectable from the menu button in the Deep Learning Pane. Default models are deep learning classifiers which are open source, known to be effective and have have been published in open access academic litrature; they are downloaded directly from a GitHub repository and then all associated settings are automtically applied. The default model selection pane also contains hyperlinks to the papers descirbing each model which will take users directly to the relvent website. 

![](resources/default_settings_humpback_1.png)

_Example models can be downloaded. Example models are models which are published, open and have been known to work well amongst the bioacoustics community. More will be added to PAMGaurd over time. If you you would like your model to become a defualt model then drop PAMGuard support an email._

## Running

### Real time

In real time, the deep learning model runs automatically when processing starts. A warning will appear if there are issues with the model and/or it cannot cope with real time speeds. 

### Viewer Mode

The deep learning module can be re-run on _detector_ data (e.g. click or clip detections) in PAMGuard _viewer_ mode. Detections can be reclassified by selecting the _Settings > Raw Deep Learning Classifier > Reclassify detections_. Select the data range in the reprocessing dialog e.g. Loaded Data and select _Start_. Detections without a deep learning annotation will have one added and detections with an existing annotation will have it overwritten. 

## Viewing and exporting results

Output from the deep learning module can be viewed in PAMGuard viewer mode, or extracted from binary files using MATLAB or R. 

### PAMGuard viewer mode

Detections form continuous raw data are shown in the datagram in the same way as all data streams in PAMGuard.

The Time base display FX is best way to view detailed data outputs from the deep learning algorithm. The time base display can display almost all data types in PAMGuard on a large variety of different data axis. For example, click detections can be displayed on an amplitude, bearing, ICI, waveform and/or frequency axis. Deep learning detections (i.e. data units which have been saved from raw data using the deep learning detector) can be displayed on the time base display in the same way as many other detections and in addition, there is a symbol manager options which allows the deep learning detections or other detections which have been classified by the deep learning module to be coloured by prediction class. This means that a manual analyst can quickly navigate to detections with high prediction values for a certain class. Hovering over or right clicking on a data unit in the time display and selecting the information button, will show the data unit’s metadata, including the prediction values for all output classes from the deep learning model. 

![](resources/bat_time_base_display.png)

_An example click detection module output coloured by deep learning annotations. Click detections are annotated with the results from the deep learning module. The symbol manager in the time base display can be used to colour the clicks by the prediction for a selected class_

Other displays also show outputs from the deep learning module. Hovering over data units in the click display will, for example, show deep learning prediction values. The spectrogram will also show deep learning detections as translucent blue boxes (these must be selected in the right click menu). 

### Symbol Manager

The deep learning classifier has a symbol manager that is used throughtout different PAMGuard displays. The symbol manager can either display deep learning detections by the prediction values of a particular class or colour the output class with the highest prediciton class. Colouring by a prediction value requires the user to select which output class they wish to display - all detections are then coloured by the output prediction values for that particular class via a selectable colour map. If colour by class is selected then each detection is coloured by the class with the maximum prediction value. The colours for each class are selectable. 

![](resources/deep_learning_symbol_manager.png)

_The options for the deep learning symbol manager_

### Data selector

The deep learning classifier has a data selector which is utilsied thorughout PAMGuard (for example for exporting detections, generating clips, showing on displays). The data selector allows users to filter detections based on a minimum prediciton values for different output classes. Classifiers with multiple classes can have different minimum predicitons values assigned to each class. The user interface allows user to use a slider to dynimically change the minimum prediciton value. The lock button clamps the minimum prediction values of all enabled output classes together.

![](resources/deep_learning_data_selector.png)

_The options for the deep learning data selector_

### MATLAB

The easiest way to export to MATLAB is to select the desired units in the time base display, right click and select the MATLAB icon. Data units will be exported to a .mat file as list of structures which is then saved to the clipboard. This file can be saved and then dragged into MATLAB to open. 

Where it is necessary to further analyse large datasets produced by PAMGuard, there is a MATLAB-PAMGuard library which can directly import the binary files which store PAMGaurd detection data. The library is simple to use with the primary function being ```loadPAMGuardBinaryFile.m. ``` This will load any binary file type (e.g. clicks, whistles, deep learning detections) and return a list of data structures with the detection data. The structures include annotations where deep learning predictions are stored. 

Here is a simple example loading up all the deep learning detections for a right whale classifier. 

```matlab
% the folder containing PAMGuard binary files
folder = '/Users/me/right_whale_project_1/PAMBinary/'; 

 %load all the detections in the folder
dldetections = loadPamguardBinaryFolder(folder, 'Deep_Learning_Classifier_Raw_Deep_Learning_Classifier_DL_detection_*.pgdf')
```

The predicitons for each class (in this case the classes are noise and right whale) are easily accessed in the structure via;

```matlab
%% access the prediciton form the first detection 
predicitons = dldetections(1).annotations.dlclassification(j).predictions;
```

The loaded detections can then be plotted by accessing the waveform data in each structure;

```matlab
% plot all the spectrograms.
clf
tiledlayout(5,5)
for i=1:length(dldetections)

    nexttile

    % generate the data for a spectrgram
    [s, w, t] = spectrogram(dldetections(i).wave,512, 384,[],sR,'yaxis');

    % create the time and frequency matrices required to plot a surface 
    [X, Y] = meshgrid(t,w);
    % plot the surface (divide and multiply by 1000 to show milliseconds and kHz respectively)
    surf(X*1000, Y/1000, 20*log10(abs(s))-140, 'EdgeColor', 'None')
    view([0,90])

    caxis([70, 140]-140)  
    ylim([0,0.5]); 
    xlabel('')
    ylabel('')

    if (mod(i,5)==0)
       c = colorbar;  
       c.Label.String = 'Amplitude (dB)'; 
    end

    %x axis only on bottom plots
    if (i>=20)
       xlabel('Time (ms)') 
    end

    %y axis only on left most plots
    if (mod(i-1,5)==0)
       ylabel('Frequency (kHz)') 
    end
```

![](resources/right_whale_detection_MATLAB.png)

_Right whale detections from a deep learning model imported and then plotted in MATLAB_

### R

In the same way as MATLAB export, the PAMGuard time base display and export selected data units directly to an R struct which can be imported easily into R.. 

R also has a well supported PAMGuard library with like for like functions compared to the MATLAB library. The PAMBinaries R library can be found [here](https://github.com/TaikiSan21/PamBinaries).

## Common bugs and mistakes

The first time you use the module and/or load a different type of model e.g. a tensorflow or pytorch model, you must be connected to the internet. 

You must install the correct version of CUDA for hardware acceleration using an Nvidea GPU. See the currently supported CUDA versions on the Pytorch and Tensorflow websites. PAMGuard bundles PyTorch 2.7.1, whose GPU build needs CUDA 12.8 or newer. Hover over (or click) the chip button next to the model selection buttons to see the PyTorch version, the compatible CUDA version, the installed CUDA toolkit, the GPUs found and the device models are expected to run on. The Deep Whistle module has the same button. 

You should always have deep learning models in their own folder. Do not have any additional jar files or other programming related things (like .dll files) in the same or sub folders. This has been known to cause issues with loading models which we have not got to the bottom of yet. 

Pytorch models must be saved using jit to be compatible with PAMGuard. 

Tensorflow models must be saved as .pb files to be opened in PAMGuard.  
